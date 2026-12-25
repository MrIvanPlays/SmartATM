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

package com.mrivanplays.smartatm.atm;

import com.mrivanplays.smartatm.SmartATMPlugin;
import com.mrivanplays.smartatm.card.CardService;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import com.mrivanplays.smartatm.note.BanknoteService;
import com.mrivanplays.smartatm.note.DepositResult;
import com.mrivanplays.smartatm.note.WithdrawResult;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** What happens when a player uses an ATM. */
public final class AtmMenu {

    private static final double MAX_DISTANCE = 8;
    private static final int PIN_LENGTH = 4;
    private static final ClickCallback.Options CLICK_OPTIONS = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(5))
            .build();

    private final SmartATMPlugin plugin;
    private final BanknoteService banknotes;
    private final CardService cards;
    private final Economy economy;

    public AtmMenu(SmartATMPlugin plugin, BanknoteService banknotes, CardService cards, Economy economy) {
        this.plugin = plugin;
        this.banknotes = banknotes;
        this.cards = cards;
        this.economy = economy;
    }

    /** Cards ask for their PIN, anything but banknotes offers a new card. */
    void use(Player player, Location atm) {
        if (!player.hasPermission("smartatm.use")) {
            player.sendRichMessage(messages().noAtmPermission());
            return;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        Optional<String> cardId = this.cards.cardIdOf(item);
        if (cardId.isPresent()) {
            openPin(player, atm, cardId.get());
        } else if (this.banknotes.isBanknote(item)) {
            player.sendRichMessage(messages().cardNeeded());
        } else {
            openOrder(player, atm);
        }
    }

    private void openOrder(Player player, Location atm) {
        this.cards.fee(player, fee -> {
            SmartATMConfiguration.Messages messages = messages();
            Component text = parse(messages.menuOrderCard());
            if (fee > 0) {
                text = text.appendNewline().append(parse(messages.menuCardFee(), amount(fee)));
            }
            ask(
                    player,
                    atm,
                    text,
                    messages.menuPin(),
                    PIN_LENGTH,
                    new Button(
                            messages.menuOrder(),
                            withPin((clicker, pin) -> this.cards.order(
                                    clicker,
                                    pin,
                                    () -> clicker.sendRichMessage(messages().cardOrdered())))));
        });
    }

    private void openPin(Player player, Location atm, String cardId) {
        SmartATMConfiguration.Messages messages = messages();
        ask(
                player,
                atm,
                parse(messages.menuEnterPin()),
                messages.menuPin(),
                PIN_LENGTH,
                new Button(
                        messages.menuContinue(),
                        withPin((clicker, pin) -> checkPin(
                                clicker, cardId, pin, account -> openAccount(clicker, atm, cardId, pin, account)))));
    }

    // The PIN is checked again on each action, as the owner may replace the card while the menu is open
    private void openAccount(Player player, Location atm, String cardId, String pin, OfflinePlayer account) {
        SmartATMConfiguration.Messages messages = messages();
        Component balance = parse(messages.menuBalance(), amount(this.economy.getBalance(account)));
        ask(
                player,
                atm,
                balance,
                messages.menuAmount(),
                12,
                new Button(
                        messages.menuWithdraw(),
                        (clicker, input) -> checkPin(clicker, cardId, pin, owner -> withdraw(clicker, owner, input))),
                new Button(
                        messages.menuDeposit(),
                        (clicker, input) -> checkPin(
                                clicker,
                                cardId,
                                pin,
                                owner -> this.banknotes
                                        .deposit(clicker, owner)
                                        .thenAccept(result -> sendResult(clicker, result)))));
    }

    private void withdraw(Player player, OfflinePlayer account, String input) {
        long amount;
        try {
            amount = Long.parseLong(input);
        } catch (NumberFormatException e) {
            player.sendRichMessage(messages().invalidAmount());
            return;
        }
        this.banknotes.withdraw(player, account, amount).thenAccept(result -> sendResult(player, result, amount));
    }

    /** Shows a window with a single text field. */
    private void ask(Player player, Location atm, Component text, String inputLabel, int maxLength, Button... buttons) {
        SmartATMConfiguration.Messages messages = messages();
        DialogBase base = DialogBase.builder(parse(messages.menuTitle()))
                .body(List.of(DialogBody.plainMessage(text)))
                .inputs(List.of(DialogInput.text("input", parse(inputLabel))
                        .maxLength(maxLength)
                        .build()))
                .build();
        DialogType type = DialogType.multiAction(Arrays.stream(buttons)
                        .map(button -> button(button, atm))
                        .toList())
                .columns(buttons.length)
                .exitAction(ActionButton.builder(parse(messages.menuClose())).build())
                .build();
        player.showDialog(Dialog.create(factory -> factory.empty().base(base).type(type)));
    }

    private ActionButton button(Button button, Location atm) {
        DialogAction action = DialogAction.customClick(
                (response, audience) -> {
                    String input = response.getText("input");
                    if (input != null && audience instanceof Player clicker) {
                        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                            // The window stays open even if the player gets teleported away
                            if (clicker.getWorld().equals(atm.getWorld())
                                    && clicker.getLocation().distance(atm) <= MAX_DISTANCE) {
                                button.onClick().accept(clicker, input.trim());
                            }
                        });
                    }
                },
                CLICK_OPTIONS);
        return ActionButton.builder(parse(button.label())).action(action).build();
    }

    /**
     * @param onClick given the player and what they typed in the text field
     */
    private record Button(String label, BiConsumer<Player, String> onClick) {}

    private BiConsumer<Player, String> withPin(BiConsumer<Player, String> action) {
        return (player, pin) -> {
            if (pin.matches("[0-9]{" + PIN_LENGTH + "}")) {
                action.accept(player, pin);
            } else {
                player.sendRichMessage(messages().invalidPin());
            }
        };
    }

    private void checkPin(Player player, String cardId, String pin, Consumer<OfflinePlayer> onCorrect) {
        this.cards.checkPin(player, cardId, pin, check -> {
            SmartATMConfiguration.Messages messages = messages();
            switch (check.status()) {
                case CORRECT -> onCorrect.accept(this.plugin.getServer().getOfflinePlayer(check.owner()));
                case WRONG_PIN -> player.sendRichMessage(messages.wrongPin());
                case BLOCKED -> player.sendRichMessage(messages.cardBlocked());
                case NOT_OWNER -> player.sendRichMessage(messages.notYourCard());
                case INVALID_CARD -> player.sendRichMessage(messages.invalidCard());
            }
        });
    }

    private void sendResult(Player player, WithdrawResult result, long amount) {
        SmartATMConfiguration.Messages messages = messages();
        String message = switch (result) {
            case SUCCESS -> messages.withdrawSuccess();
            case INVALID_AMOUNT -> messages.invalidAmount();
            case INSUFFICIENT_FUNDS -> messages.insufficientFunds();
            case INVENTORY_FULL -> messages.inventoryFull();
            case BUSY -> messages.busy();
            case PLAYER_UNAVAILABLE, ERROR -> messages.error();
        };
        player.sendRichMessage(message, amount(amount));
    }

    private void sendResult(Player player, DepositResult result) {
        SmartATMConfiguration.Messages messages = messages();
        if (result.amount() > 0) {
            player.sendRichMessage(messages.depositSuccess(), amount(result.amount()));
        }
        switch (result.status()) {
            case SUCCESS -> {}
            case NO_BANKNOTES -> player.sendRichMessage(messages.noBanknotes());
            case INVALID_BANKNOTES -> player.sendRichMessage(messages.invalidBanknote());
            case BUSY -> player.sendRichMessage(messages.busy());
            case ERROR -> player.sendRichMessage(messages.error());
        }
    }

    private SmartATMConfiguration.Messages messages() {
        return this.plugin.configProvider().config().messages();
    }

    private TagResolver amount(double amount) {
        return Placeholder.unparsed("amount", this.economy.format(amount));
    }

    private static Component parse(String message, TagResolver... placeholders) {
        return MiniMessage.miniMessage().deserialize(message, placeholders);
    }
}
