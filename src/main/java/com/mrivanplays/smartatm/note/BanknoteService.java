/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.smartatm.note;

import com.mrivanplays.smartatm.SmartATMPlugin;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import com.mrivanplays.smartatm.db.IssuedNote;
import com.mrivanplays.smartatm.db.Store;
import com.mrivanplays.smartatm.item.IdItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.IllegalPluginAccessException;

/**
 * Exchanges Vault balance for banknotes and vice versa.
 *
 * <p>Call from the main thread only. The returned futures complete there as well.
 */
public final class BanknoteService {

    private final SmartATMPlugin plugin;
    private final Store store;
    private final Economy economy;
    private final Logger logger;
    private final IdItem banknoteItem;

    /** Players with an exchange in progress */
    private final Set<UUID> busy = new HashSet<>();

    /** Kept here, as the scheduler drops its tasks when the plugin is disabled */
    private final BlockingQueue<Runnable> mainThreadTasks = new LinkedBlockingQueue<>();

    public BanknoteService(SmartATMPlugin plugin, Store store, Economy economy) {
        this.plugin = plugin;
        this.store = store;
        this.economy = economy;
        this.logger = plugin.getLogger();
        this.banknoteItem = new IdItem(new NamespacedKey(plugin, "banknote_serial"));
    }

    /** Takes the amount from the account and gives the player a single banknote worth that much. */
    public CompletableFuture<WithdrawResult> withdraw(Player player, OfflinePlayer account, long amount) {
        WithdrawResult check = checkWithdraw(player, account, amount);
        if (check != WithdrawResult.SUCCESS) {
            return CompletableFuture.completedFuture(check);
        }
        if (!this.busy.add(player.getUniqueId())) {
            return CompletableFuture.completedFuture(WithdrawResult.BUSY);
        }

        // Issued first, so that the money is taken and the banknote given in the same tick
        CompletableFuture<WithdrawResult> exchange = query(() -> this.store.issue(amount))
                .thenApplyAsync(note -> handOver(player, account, note), this::runOnMain);
        return finish(player, exchange, WithdrawResult.ERROR);
    }

    public boolean isBanknote(ItemStack item) {
        return this.banknoteItem.idOf(item).isPresent();
    }

    /** Redeems all banknotes in the player's inventory into the account. */
    public CompletableFuture<DepositResult> deposit(Player player, OfflinePlayer account) {
        if (!this.busy.add(player.getUniqueId())) {
            return CompletableFuture.completedFuture(new DepositResult(DepositResult.Status.BUSY, 0));
        }
        // Taken first, so that they can't be traded away in the meantime
        List<ItemStack> taken = takeBanknotes(player.getInventory());
        if (taken.isEmpty()) {
            this.busy.remove(player.getUniqueId());
            return CompletableFuture.completedFuture(new DepositResult(DepositResult.Status.NO_BANKNOTES, 0));
        }

        // Whatever is left in the list at the end is given back
        List<String> serials = taken.stream().map(this::serialOf).toList();
        CompletableFuture<DepositResult> exchange = query(() -> this.store.redeem(serials))
                .thenComposeAsync(notes -> payOut(player, account, notes, taken), this::runOnMain);
        return finish(player, exchange, new DepositResult(DepositResult.Status.ERROR, 0))
                .thenApply(result -> {
                    giveBack(player, taken);
                    return result;
                });
    }

    /** Blocks until the exchanges in progress are done. To be called when the plugin is disabled. */
    public void finishPending() {
        try {
            while (!this.busy.isEmpty()) {
                Runnable task = this.mainThreadTasks.poll(10, TimeUnit.SECONDS);
                if (task == null) {
                    this.logger.severe("Database not responding, gave up on the exchanges of " + this.busy);
                    return;
                }
                task.run();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private WithdrawResult checkWithdraw(Player player, OfflinePlayer account, long amount) {
        if (amount <= 0) {
            return WithdrawResult.INVALID_AMOUNT;
        }
        if (player.getInventory().firstEmpty() == -1) {
            return WithdrawResult.INVENTORY_FULL;
        }
        return this.economy.has(account, amount) ? WithdrawResult.SUCCESS : WithdrawResult.INSUFFICIENT_FUNDS;
    }

    private WithdrawResult handOver(Player requester, OfflinePlayer account, IssuedNote note) {
        // They may have left or died, or the money may have been spent since
        Player player = this.plugin.getServer().getPlayer(requester.getUniqueId());
        WithdrawResult result = player == null || player.isDead()
                ? WithdrawResult.PLAYER_UNAVAILABLE
                : checkWithdraw(player, account, note.value());

        if (result == WithdrawResult.SUCCESS) {
            ItemStack item = createItem(note);
            EconomyResponse charge = this.economy.withdrawPlayer(account, note.value());
            if (charge.transactionSuccess()) {
                player.getInventory().addItem(item);
                return WithdrawResult.SUCCESS;
            }
            this.logger.warning("Could not charge " + account.getUniqueId() + ": " + charge.errorMessage);
            result = WithdrawResult.ERROR;
        }

        query(() -> this.store.redeem(List.of(note.serial()))); // nobody got it
        return result;
    }

    private ItemStack createItem(IssuedNote note) {
        SmartATMConfiguration config = this.plugin.configProvider().config();
        TagResolver placeholders = TagResolver.resolver(
                Placeholder.unparsed("amount", this.economy.format(note.value())),
                Placeholder.unparsed("serial", note.serial()));
        return this.banknoteItem.create(
                note.serial(),
                config.banknoteType(),
                MiniMessage.miniMessage().deserialize(config.banknoteName(), placeholders),
                config.loreTransformed(placeholders));
    }

    private List<ItemStack> takeBanknotes(PlayerInventory inventory) {
        List<ItemStack> taken = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && isBanknote(item)) {
                taken.add(item.clone());
                inventory.setItem(slot, null);
            }
        }
        return taken;
    }

    private String serialOf(ItemStack banknote) {
        return this.banknoteItem.idOf(banknote).orElseThrow();
    }

    /** Pays for the redeemed notes, removing them from the taken items. */
    private CompletableFuture<DepositResult> payOut(
            Player player, OfflinePlayer account, List<IssuedNote> notes, List<ItemStack> taken) {
        long total = notes.stream().mapToLong(IssuedNote::value).sum();

        // On shutdown, the economy plugin may get disabled before us
        if (total > 0
                && !(this.economy.isEnabled()
                        && this.economy.depositPlayer(account, total).transactionSuccess())) {
            this.logger.warning("Could not pay " + total + " to " + account.getUniqueId() + ", restoring "
                    + notes.stream().map(IssuedNote::serial).toList());
            return query(() -> {
                this.store.restore(notes);
                return new DepositResult(DepositResult.Status.ERROR, 0);
            });
        }

        // One serial pays for one item, any copies of it stay in the list
        Set<String> redeemed = notes.stream().map(IssuedNote::serial).collect(Collectors.toCollection(HashSet::new));
        taken.removeIf(item -> redeemed.remove(serialOf(item)));
        if (taken.isEmpty()) {
            return CompletableFuture.completedFuture(new DepositResult(DepositResult.Status.SUCCESS, total));
        }
        this.logger.warning(player.getName() + " tried to deposit duped or unknown banknotes: "
                + taken.stream().map(this::serialOf).toList());
        notifyStaff(player, taken.size());
        return CompletableFuture.completedFuture(new DepositResult(DepositResult.Status.INVALID_BANKNOTES, total));
    }

    private void notifyStaff(Player depositor, int invalidBanknotes) {
        String message = this.plugin.configProvider().config().messages().staffInvalidBanknotes();
        for (Player staff : this.plugin.getServer().getOnlinePlayers()) {
            if (staff.hasPermission("smartatm.notify")) {
                staff.sendRichMessage(
                        message,
                        Placeholder.unparsed("player", depositor.getName()),
                        Placeholder.unparsed("count", String.valueOf(invalidBanknotes)));
            }
        }
    }

    private void giveBack(Player depositor, List<ItemStack> banknotes) {
        Player player = this.plugin.getServer().getPlayer(depositor.getUniqueId());
        for (ItemStack item : banknotes) {
            if (player == null) {
                this.logger.severe(depositor.getName() + " left before getting back banknote " + serialOf(item));
            } else if (player.isDead() || player.getInventory().firstEmpty() == -1) {
                player.getWorld().dropItem(player.getLocation(), item);
            } else {
                player.getInventory().addItem(item);
            }
        }
    }

    private <T> CompletableFuture<T> finish(Player player, CompletableFuture<T> exchange, T errorResult) {
        return exchange.handleAsync(
                (result, error) -> {
                    this.busy.remove(player.getUniqueId());
                    if (error != null) {
                        this.logger.log(Level.SEVERE, "An exchange of " + player.getName() + " failed", error);
                        return errorResult;
                    }
                    return result;
                },
                this::runOnMain);
    }

    private <T> CompletableFuture<T> query(Callable<T> query) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Runnable task = () -> {
            try {
                future.complete(query.call());
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        };
        if (this.plugin.isEnabled()) {
            this.plugin.getServer().getAsyncScheduler().runNow(this.plugin, scheduled -> task.run());
        } else {
            task.run();
        }
        return future;
    }

    private void runOnMain(Runnable task) {
        if (this.plugin.getServer().isPrimaryThread()) {
            task.run();
            return;
        }
        this.mainThreadTasks.add(task);
        if (this.plugin.isEnabled()) {
            try {
                this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                    Runnable next = this.mainThreadTasks.poll();
                    if (next != null) {
                        next.run();
                    }
                });
            } catch (IllegalPluginAccessException ignored) {
                // Got disabled just now, finishPending() will run it
            }
        }
    }
}
