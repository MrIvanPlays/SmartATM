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

package com.mrivanplays.smartatm.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mrivanplays.smartatm.SmartATMPlugin;
import com.mrivanplays.smartatm.UpdateChecker;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.strokkur.commands.Aliases;
import net.strokkur.commands.Command;
import net.strokkur.commands.DefaultExecutes;
import net.strokkur.commands.Executes;
import net.strokkur.commands.paper.Description;
import net.strokkur.commands.paper.Executor;
import net.strokkur.commands.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@Command("smartatm")
@Aliases({"atm", "satm"})
@Description("SmartATM plugin commands")
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class SmartATMCommand {

    private final SmartATMPlugin plugin;

    @DefaultExecutes
    @Executes("help")
    @Permission("smartatm.help")
    void help(CommandSender sender) {
        String commands = Stream.of("reload", "create", "remove", "block", "help", "info")
                .filter(command -> sender.hasPermission("smartatm." + command))
                .collect(Collectors.joining("|", "<", ">"));
        sender.sendRichMessage(
                plugin.configProvider().config().messages().commandHelpMap(),
                Placeholder.unparsed("commands", commands));
    }

    @Executes("info")
    @Permission("smartatm.info")
    void info(CommandSender sender) {
        sender.sendRichMessage(
                plugin.configProvider().config().messages().infoCommand(),
                Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()),
                Placeholder.unparsed(
                        "authors", String.join(", ", plugin.getPluginMeta().getAuthors())));
        if (plugin.configProvider().config().updateCheck()) {
            UpdateChecker.run(plugin.getPluginMeta().getVersion()).whenComplete((result, ex) -> {
                if (ex != null) {
                    sender.sendRichMessage(
                            plugin.configProvider().config().messages().updateCheckFailed());
                    plugin.getLogger().log(Level.SEVERE, "Failed to check for updates", ex);
                    return;
                }

                UpdateChecker.handleResult(result, new UpdateChecker.CommandSenderLoggingFunction(plugin, sender));
            });
        }
    }

    @Executes("reload")
    @Permission("smartatm.reload")
    void reload(CommandSender sender) {
        plugin.configProvider().reload();
        sender.sendRichMessage(plugin.configProvider().config().messages().reloadSuccess());
    }

    @Executes("create")
    @Permission("smartatm.create")
    void create(@Executor Player player) {
        SmartATMConfiguration.Messages messages =
                plugin.configProvider().config().messages();
        Block block = player.getTargetBlockExact(5);
        boolean created = block != null && plugin.atms().create(block);
        player.sendRichMessage(created ? messages.atmCreated() : messages.atmNotPossible());
    }

    @Executes("remove")
    @Permission("smartatm.remove")
    void remove(@Executor Player player) {
        SmartATMConfiguration.Messages messages =
                plugin.configProvider().config().messages();
        Block block = player.getTargetBlockExact(5);
        boolean removed = block != null && plugin.atms().remove(block);
        player.sendRichMessage(removed ? messages.atmRemoved() : messages.atmNotFound());
    }

    @Executes("block")
    @Permission("smartatm.block")
    void block(CommandSender sender, @OnlinePlayers String player) {
        OfflinePlayer owner = plugin.getServer().getOfflinePlayerIfCached(player);
        if (owner == null) {
            sender.sendRichMessage(
                    plugin.configProvider().config().messages().staffUnknownPlayer(),
                    Placeholder.unparsed("player", player));
            return;
        }
        plugin.cards().block(sender, owner);
    }

    @OnlinePlayers
    static CompletableFuture<Suggestions> suggestOnlinePlayers(
            CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(online.getName());
            }
        }
        return builder.buildFuture();
    }
}
