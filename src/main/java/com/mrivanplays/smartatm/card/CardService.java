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

package com.mrivanplays.smartatm.card;

import com.mrivanplays.smartatm.SmartATMPlugin;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import com.mrivanplays.smartatm.db.PinCheck;
import com.mrivanplays.smartatm.db.Store;
import com.mrivanplays.smartatm.item.IdItem;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Bank cards. Anyone who has a card and knows its PIN can use it.
 *
 * <p>Call from the main thread only. Callbacks run there as well.
 */
public final class CardService {

    private final SmartATMPlugin plugin;
    private final Store store;
    private final Economy economy;
    private final IdItem cardItem;

    /** Players waiting for the database */
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public CardService(SmartATMPlugin plugin, Store store, Economy economy) {
        this.plugin = plugin;
        this.store = store;
        this.economy = economy;
        this.cardItem = new IdItem(new NamespacedKey(plugin, "card_id"));
    }

    public Optional<String> cardIdOf(ItemStack item) {
        return this.cardItem.idOf(item);
    }

    /** Looks up what a new card costs the player. */
    public void fee(Player player, Consumer<Double> callback) {
        query(player, () -> this.store.hasCard(player.getUniqueId()), hasCard -> {
            SmartATMConfiguration config = this.plugin.configProvider().config();
            callback.accept(hasCard ? config.cardFee() : config.firstCardFee());
        });
    }

    /** Sells the player a new card, making their previous one invalid. */
    public void order(Player player, String pin, Runnable onSuccess) {
        fee(player, fee -> {
            if (fee > 0 && !this.economy.has(player, fee)) {
                player.sendRichMessage(
                        this.plugin.configProvider().config().messages().insufficientFunds());
                return;
            }
            query(
                    player,
                    () -> this.store.issueCard(player.getUniqueId(), pin),
                    cardId -> {
                        if (deliver(player, cardId, fee)) {
                            onSuccess.run();
                        } else {
                            cancel(player);
                        }
                    },
                    () -> cancel(player));
        });
    }

    private boolean deliver(Player player, String cardId, double fee) {
        SmartATMConfiguration.Messages messages =
                this.plugin.configProvider().config().messages();
        if (player.isDead()) {
            player.sendRichMessage(messages.error());
            return false;
        }
        // Charged only now, so that nobody pays for a card they don't get
        if (fee > 0 && !this.economy.withdrawPlayer(player, fee).transactionSuccess()) {
            player.sendRichMessage(messages.insufficientFunds());
            return false;
        }
        this.store.cardDelivered(player.getUniqueId());
        for (ItemStack leftover :
                player.getInventory().addItem(createItem(player, cardId)).values()) {
            player.getWorld().dropItem(player.getLocation(), leftover);
        }
        return true;
    }

    private void cancel(Player player) {
        this.plugin.getServer().getAsyncScheduler().runNow(this.plugin, scheduled -> {
            try {
                this.store.cancelCard(player.getUniqueId());
            } catch (Exception e) {
                this.plugin.getLogger().log(Level.SEVERE, "Could not cancel the card of " + player.getName(), e);
            }
        });
    }

    private ItemStack createItem(Player owner, String cardId) {
        SmartATMConfiguration config = this.plugin.configProvider().config();
        TagResolver placeholder = Placeholder.unparsed("owner", owner.getName());
        return this.cardItem.create(
                cardId,
                config.cardType(),
                MiniMessage.miniMessage().deserialize(config.cardName(), placeholder),
                config.cardLoreTransformed(placeholder));
    }

    public void checkPin(Player player, String cardId, String pin, Consumer<PinCheck> callback) {
        SmartATMConfiguration config = this.plugin.configProvider().config();
        UUID user = config.robbedCardsWork() ? null : player.getUniqueId();
        int maxWrongPins = Math.max(1, config.maxWrongPins()); // 0 would block every card
        query(player, () -> this.store.checkPin(cardId, pin, user, maxWrongPins), callback);
    }

    /** Blocks the player's card until they order another. */
    public void block(CommandSender sender, OfflinePlayer owner) {
        SmartATMConfiguration.Messages messages =
                this.plugin.configProvider().config().messages();
        String name = String.valueOf(owner.getName());
        this.plugin.getServer().getAsyncScheduler().runNow(this.plugin, scheduled -> {
            try {
                boolean blocked = this.store.blockCard(owner.getUniqueId());
                sender.sendRichMessage(
                        blocked ? messages.staffCardBlocked() : messages.staffNoCard(),
                        Placeholder.unparsed("player", name));
            } catch (Exception e) {
                this.plugin.getLogger().log(Level.SEVERE, "Could not block the card of " + name, e);
                sender.sendRichMessage(messages.error());
            }
        });
    }

    private <T> void query(Player player, Callable<T> query, Consumer<T> callback) {
        query(player, query, callback, () -> {});
    }

    // If the server stops, neither callback is called. Cards which weren't delivered get cancelled by the store.
    private <T> void query(Player player, Callable<T> query, Consumer<T> callback, Runnable onLeft) {
        SmartATMConfiguration.Messages messages =
                this.plugin.configProvider().config().messages();
        if (!this.busy.add(player.getUniqueId())) {
            player.sendRichMessage(messages.busy());
            return;
        }
        this.plugin.getServer().getAsyncScheduler().runNow(this.plugin, scheduled -> {
            T result;
            try {
                result = query.call();
            } catch (Exception e) {
                this.plugin.getLogger().log(Level.SEVERE, "Card query of " + player.getName() + " failed", e);
                player.sendRichMessage(messages.error());
                return;
            } finally {
                this.busy.remove(player.getUniqueId()); // before the callback, which may query again
            }
            if (this.plugin.isEnabled()) {
                this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                    if (player.isConnected()) {
                        callback.accept(result);
                    } else {
                        onLeft.run();
                    }
                });
            }
        });
    }
}
