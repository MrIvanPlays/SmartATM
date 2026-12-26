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

package com.mrivanplays.smartatm.config;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholder;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AdvancedEnumSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import com.mrivanplays.smartatm.SmartATMPlugin;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;

@ConfigVersion(
        value = 1,
        comments = {"Do not change this number, it is used for updating the config"})
@Comment("SmartATM configuration for SmartATM v.%version%")
@Getter
@Accessors(fluent = true)
@SuppressWarnings("FieldMayBeFinal")
public class SmartATMConfiguration {

    @Comment("Whether to check for updates on plugin start up")
    private boolean updateCheck = true;

    @Comment("Banknote material type")
    @Comment("If there are existing banknotes, changing this would break them")
    private Material banknoteType = Material.PAPER;

    @Comment("The name of the banknote")
    private String banknoteName = "<bold><white>Banknote";

    @Comment("The lore of the banknote")
    @Comment("Available placeholders:")
    @Comment(" - <amount> for the amount (example $1000)")
    @Comment(" - <serial> for the serial number of the banknote (example 2abcrd)")
    private List<String> banknoteLore = List.of("<yellow>Amount: <green><amount>", "<yellow>Serial: <green><serial>");

    @Comment("Bank card material type")
    private Material cardType = Material.PAPER;

    @Comment("Whether a robbed card works for anyone who knows its PIN. If not, only its owner can use it.")
    private boolean robbedCardsWork = true;

    @Comment("How many wrong PINs in a row block a card, at least 1")
    private int maxWrongPins = 3;

    @Comment("What a player's first bank card costs, 0 to make it free")
    private double firstCardFee = 0;

    @Comment("What every bank card after the first one costs, 0 to make it free")
    private double cardFee = 100;

    @Comment("The name of the bank card")
    private String cardName = "<bold><aqua>Bank Card";

    @Comment("The lore of the bank card")
    @Comment("Available placeholders:")
    @Comment(" - <owner> for the name of the owner")
    private List<String> cardLore = List.of("<yellow>Owner: <green><owner>");

    @ConfigObject
    private Messages messages = new Messages();

    @Comment("All configurable messages")
    @Getter
    @Accessors(fluent = true)
    public static class Messages {

        private String reloadSuccess = "<green>Configuration reloaded successfully!";

        @Comment("<commands> is replaced with the commands the sender has permission to.")
        private String commandHelpMap = "<red>Usage: /atm <commands>";

        private String atmCreated = "<green>This block is now an ATM.";
        private String atmRemoved = "<green>This block is no longer an ATM.";
        private String atmNotPossible = "<red>Look at a player head, ender chest, barrel, sign, or similar block.";
        private String atmNotFound = "<red>You are not looking at an ATM.";
        private String atmProtected = "<red>ATMs cannot be broken.";

        @Comment("/atm block, <player> is the owner of the card")
        private String staffCardBlocked = "<green>The card of <player> is now blocked.";

        private String staffNoCard = "<red><player> has no card.";
        private String staffUnknownPlayer = "<red>No player named <player> has been here.";

        @Comment("Sent to everyone with the permission smartatm.notify when a player tries to deposit duped or")
        @Comment("otherwise invalid banknotes. <player> is who tried, <count> is how many banknotes.")
        private String staffInvalidBanknotes =
                "<red>[ATM] <white><player></white> tried to deposit <white><count></white> invalid banknote(s).";

        @Comment("The ATM menu. <amount> is the balance of the card's owner.")
        private String menuTitle = "ATM";

        private String menuBalance = "Balance: <green><amount>";
        private String menuAmount = "Amount";
        private String menuWithdraw = "Withdraw";
        private String menuDeposit = "Deposit all banknotes";
        private String menuClose = "Close";
        private String menuEnterPin = "Enter the PIN of this card.";
        private String menuOrderCard = "Choose a 4-digit PIN for your new card. Your previous card will stop working.";

        @Comment("Shown below menuOrderCard, unless the card is free")
        private String menuCardFee = "Fee: <yellow><amount>";

        private String menuPin = "PIN";
        private String menuContinue = "Continue";
        private String menuOrder = "Order card";

        @Comment("<amount> is the amount withdrawn or deposited")
        private String withdrawSuccess = "<green>You withdrew <amount>.";

        private String depositSuccess = "<green>You deposited <amount>.";
        private String noAtmPermission = "<red>You are not allowed to use ATMs.";
        private String cardNeeded = "<red>Use a card on the ATM to deposit banknotes.";
        private String noBanknotes = "<red>You have no banknotes to deposit.";
        private String invalidAmount = "<red>Enter a whole number above 0.";
        private String insufficientFunds = "<red>You don't have enough money.";
        private String inventoryFull = "<red>Your inventory is full.";
        private String invalidBanknote = "<red>This banknote is not valid.";
        private String cardOrdered = "<green>Here is your new card. Use it on any ATM.";
        private String invalidPin = "<red>The PIN has to be 4 digits.";
        private String wrongPin = "<red>Wrong PIN.";
        private String cardBlocked = "<red>This card is blocked. The owner can order a new one.";
        private String notYourCard = "<red>This card belongs to someone else.";
        private String invalidCard = "<red>This card has been replaced by a newer one.";
        private String busy = "<red>Please wait for your last transaction to finish.";
        private String error = "<red>Something went wrong, please try again later.";

        @Multiline('|')
        private String infoCommand = """
            <green>You are running SmartATM version <version>
            <green>Authors: <authors>
            <green>View sources on <white><bold><click:open_url:https://github.com/MrIvanPlays/SmartATM>GitHub</click></white>\
            """;

        private String updateCheckFailed = "<red>Failed to check for updates.";
        private String updateCheckDev = "<yellow>Could not parse current version. Self-compiled build?";
        private String updateCheckBuild = "<yellow>Could not check for updates (buildsBehind = -1)";
        private String updateCheckLatest = "<green>You are running the latest version of SmartATM!";

        @Comment("Available placeholders: <version> - latest version, <behind> - build(s) behind")
        @Multiline('|')
        private String updateCheckAvailable = """
            <yellow>A new version of SmartATM is available, <green><version>
            <yellow>You are <bold><behind></bold> build(s) behind.
            """;
    }

    public List<Component> loreTransformed(TagResolver... placeholders) {
        return transform(banknoteLore, placeholders);
    }

    public List<Component> cardLoreTransformed(TagResolver... placeholders) {
        return transform(cardLore, placeholders);
    }

    private static List<Component> transform(List<String> lines, TagResolver... placeholders) {
        return lines.stream()
                .map(line -> MiniMessage.miniMessage().deserialize(line, placeholders))
                .collect(Collectors.toList());
    }

    @RequiredArgsConstructor
    public static final class Provider {

        private static final Settings SETTINGS = new Settings()
                .put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.USE_DEFAULT_VALUE)
                .put(ACDefaultSettings.REPORT_ALL_ERRORS, true)
                .put(ACDefaultSettings.SCHEMA_REFERENCE, "./config.schema.json");

        private final SmartATMPlugin plugin;

        @Getter
        @Accessors(fluent = true)
        private SmartATMConfiguration config;

        public void firstLoad() {
            this.config = new SmartATMConfiguration();
            CommentPlaceholderRegistry.INSTANCE.registerPlaceholder(CommentPlaceholder.simple(
                    "%version%", this.plugin.getPluginMeta().getVersion()));
            SerializerRegistry.INSTANCE.registerSerializer(
                    Material.class, AdvancedEnumSerializer.forEnum(Material.class));
            YamlConfig.getConfigResolver()
                    .schema(this.config)
                    .writeIfMissing(this.plugin.getDataPath().resolve("config.schema.json"));
            this.callResolver();
        }

        private void callResolver() {
            try {
                YamlConfig.getConfigResolver()
                        .loadOrDump(this.config, this.plugin.getDataPath().resolve("config.yml"), SETTINGS);
            } catch (ConfigLoadException e) {
                plugin.getLogger().severe(e.getMessage());
            }
        }

        public void reload() {
            this.config = new SmartATMConfiguration();
            this.callResolver();
        }
    }
}
