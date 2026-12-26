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

import com.mrivanplays.smartatm.atm.AtmBlocks;
import com.mrivanplays.smartatm.atm.AtmMenu;
import com.mrivanplays.smartatm.card.CardService;
import com.mrivanplays.smartatm.command.SmartATMCommandBrigadier;
import com.mrivanplays.smartatm.config.SmartATMConfiguration;
import com.mrivanplays.smartatm.db.Store;
import com.mrivanplays.smartatm.note.BanknoteService;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.sql.SQLException;
import java.util.logging.Level;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

@Accessors(fluent = true)
@Getter
public class SmartATMPlugin extends JavaPlugin {

    private SmartATMConfiguration.Provider configProvider;
    private Store store;
    private BanknoteService banknotes;
    private CardService cards;
    private AtmBlocks atms;

    @Override
    public void onLoad() {
        this.configProvider = new SmartATMConfiguration.Provider(this);
        this.configProvider.firstLoad();
    }

    @Override
    public void onEnable() {
        try {
            this.store = new Store(getDataPath().resolve("banknotes.db"));
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not open the banknote database, disabling", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // Runs once all plugins are enabled, so the economy plugin has registered itself by then
        getServer().getScheduler().runTask(this, this::setupAtms);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            SmartATMCommandBrigadier.register(event.registrar(), this);
        });
        getLogger().info("Enabled SmartATM v" + getPluginMeta().getVersion());
        if (this.configProvider.config().updateCheck()) {
            getLogger().info("Running an update check, please wait");
            UpdateChecker.run(this.getPluginMeta().getVersion()).whenComplete((result, ex) -> {
                if (ex != null) {
                    getLogger().log(Level.SEVERE, "Failed to check for updates", ex);
                    return;
                }
                UpdateChecker.handleResult(result, new UpdateChecker.ConsoleLoggingFunction(getLogger()));
            });
        }
    }

    private void setupAtms() {
        RegisteredServiceProvider<Economy> registration =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (registration == null) {
            getLogger().severe("No economy plugin found, disabling. Vault needs one, for example EssentialsX.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Economy economy = registration.getProvider();
        this.banknotes = new BanknoteService(this, this.store, economy);
        this.cards = new CardService(this, this.store, economy);
        this.atms = new AtmBlocks(this, new AtmMenu(this, this.banknotes, this.cards, economy));
        getServer().getPluginManager().registerEvents(this.atms, this);
    }

    @Override
    public void onDisable() {
        if (this.banknotes != null) {
            this.banknotes.finishPending();
        }
        if (this.store != null) {
            try {
                this.store.close();
            } catch (SQLException e) {
                getLogger().log(Level.SEVERE, "Could not close the database properly", e);
            }
        }
        getLogger().info("Disabled SmartATM");
    }
}
