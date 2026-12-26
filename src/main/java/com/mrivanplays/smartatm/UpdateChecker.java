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

package com.mrivanplays.smartatm;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.logging.Logger;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;

public final class UpdateChecker {

    private static final URI CHECK = URI.create("https://api.github.com/repos/MrIvanPlays/SmartATM/releases/latest");
    private static final HttpClient CLIENT =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private static final Gson GSON = new Gson();

    private UpdateChecker() {
        throw new IllegalStateException("Instantiation of utility class");
    }

    public static void handleResult(Result result, BiConsumer<String, Result> log) {
        switch (result.genericResult()) {
            case FETCH_FAIL -> log.accept("failed", result);
            case DEV_BUILD -> log.accept("dev_build", result);
            case FETCH_SUCCESS -> {
                if (result.buildsBehind() == -1) {
                    log.accept("behind-1", result);
                    return;
                }
                if (result.buildsBehind() == 0) {
                    log.accept("latest", result);
                } else {
                    log.accept("newVersion", result);
                }
            }
        }
    }

    public static CompletableFuture<Result> run(String currentVersion) {
        PluginVersion current = PluginVersion.parseFromMeta(currentVersion);
        if (current.unknownBuildNumber()) {
            return CompletableFuture.completedFuture(new Result(Result.EnumValue.DEV_BUILD, current, null));
        }

        HttpRequest request = HttpRequest.newBuilder(CHECK)
                .GET()
                .timeout(Duration.ofSeconds(30))
                .build();

        return CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        return new Result(Result.EnumValue.FETCH_FAIL, current, null);
                    }
                    return new Result(
                            Result.EnumValue.FETCH_SUCCESS,
                            current,
                            PluginVersion.parseFromMeta(GSON.fromJson(response.body(), JsonObject.class)
                                    .get("tag_name")
                                    .getAsString()));
                });
    }

    public record Result(EnumValue genericResult, PluginVersion currentVersion, PluginVersion latestVersion) {

        public int buildsBehind() {
            if (latestVersion == null || latestVersion.unknownBuildNumber() || currentVersion.unknownBuildNumber()) {
                return -1;
            }
            return Math.max(0, latestVersion.buildNumber() - currentVersion.buildNumber());
        }

        public enum EnumValue {
            FETCH_SUCCESS,
            FETCH_FAIL,
            DEV_BUILD
        }
    }

    public record PluginVersion(String version, int buildNumber, boolean unknownBuildNumber) {

        public static PluginVersion parseFromMeta(String metaVersion) {
            if (!metaVersion.contains("-")) {
                throw new IllegalArgumentException("Illegal plugin version provided " + metaVersion);
            }
            String[] parts = metaVersion.split("-");
            if (parts[1].equalsIgnoreCase("bunknown")) {
                return new PluginVersion(parts[0], -1, true);
            }
            return new PluginVersion(parts[0], Integer.parseInt(parts[1].replace("b", "")), false);
        }
    }

    @RequiredArgsConstructor
    public static final class ConsoleLoggingFunction implements BiConsumer<String, Result> {
        private final Logger logger;

        @Override
        public void accept(String s, Result result) {
            switch (s) {
                case "failed":
                    this.logger.warning("Failed to check for updates");
                    break;
                case "dev_build":
                    this.logger.warning("Could not parse current version. Self-compiled build?");
                    break;
                case "behind-1":
                    this.logger.warning("Could not check for updates (buildsBehind = -1)");
                    break;
                case "latest":
                    this.logger.info("You are running the latest version");
                    break;
                case "newVersion":
                    String newVersionConstructed = result.latestVersion().version() + "-b"
                            + result.latestVersion().buildNumber();
                    this.logger.info("A new version is available, " + newVersionConstructed);
                    this.logger.info("You are " + result.buildsBehind() + " build(s) behind");
                    break;
                default:
                    throw new IllegalArgumentException("Unknown result " + s);
            }
        }
    }

    @RequiredArgsConstructor
    public static final class CommandSenderLoggingFunction implements BiConsumer<String, Result> {

        private final SmartATMPlugin plugin;
        private final CommandSender sender;

        @Override
        public void accept(String s, Result result) {
            SmartATMConfiguration.Messages messages =
                    this.plugin.configProvider().config().messages();
            switch (s) {
                case "failed":
                    sender.sendRichMessage(messages.updateCheckFailed());
                    break;
                case "dev_build":
                    sender.sendRichMessage(messages.updateCheckDev());
                    break;
                case "behind-1":
                    sender.sendRichMessage(messages.updateCheckBuild());
                    break;
                case "latest":
                    sender.sendRichMessage(messages.updateCheckLatest());
                    break;
                case "newVersion":
                    String newVersionConstructed = result.latestVersion().version() + "-b"
                            + result.latestVersion().buildNumber();
                    sender.sendRichMessage(
                            messages.updateCheckAvailable(),
                            Placeholder.unparsed("version", newVersionConstructed),
                            Placeholder.unparsed("behind", String.valueOf(result.buildsBehind())));
                    break;
                default:
                    throw new IllegalArgumentException("Unknown result " + s);
            }
        }
    }
}
