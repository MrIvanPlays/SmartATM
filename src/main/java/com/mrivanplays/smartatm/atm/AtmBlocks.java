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

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import com.mrivanplays.smartatm.SmartATMPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

/** Blocks marked as ATMs. The mark is stored in the block itself, so only tile entities can be ATMs. */
public final class AtmBlocks implements Listener {

    private final SmartATMPlugin plugin;
    private final AtmMenu menu;
    private final NamespacedKey key;

    public AtmBlocks(SmartATMPlugin plugin, AtmMenu menu) {
        this.plugin = plugin;
        this.menu = menu;
        this.key = new NamespacedKey(plugin, "atm");
    }

    /** Returns false if the block can't be an ATM. */
    public boolean create(Block block) {
        if (!(block.getState() instanceof TileState state)) {
            return false;
        }
        state.getPersistentDataContainer().set(this.key, PersistentDataType.BOOLEAN, true);
        return state.update();
    }

    /** Returns false if the block isn't an ATM. */
    public boolean remove(Block block) {
        if (!isAtm(block) || !(block.getState() instanceof TileState state)) {
            return false;
        }
        state.getPersistentDataContainer().remove(this.key);
        return state.update();
    }

    private boolean isAtm(Block block) {
        return block.getState(false) instanceof TileState state
                && state.getPersistentDataContainer().has(this.key);
    }

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || !isAtm(block)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) { // the event is called for both hands
            this.menu.use(event.getPlayer(), block.getLocation());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isAtm(event.getBlock())) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            player.sendRichMessage(
                    this.plugin.configProvider().config().messages().atmProtected());
        }
    }

    /** Water, pistons and such */
    @EventHandler(ignoreCancelled = true)
    public void onDestroy(BlockDestroyEvent event) {
        if (isAtm(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isAtm);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isAtm);
    }
}
