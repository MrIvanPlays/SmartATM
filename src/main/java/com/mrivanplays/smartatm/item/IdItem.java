/*
 * Copyright (c) 2026 Ivan Pekov and Contributors
 *
 * This file is part of SmartATM.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.smartatm.item;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Items which carry nothing but the ID of something in the database. */
@RequiredArgsConstructor
public final class IdItem {

    private final NamespacedKey key;

    public ItemStack create(String id, Material material, Component name, List<Component> lore) {
        ItemStack item = ItemStack.of(material);
        item.editMeta(meta -> {
            meta.displayName(withoutItalic(name));
            meta.lore(lore.stream().map(IdItem::withoutItalic).toList());
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(this.key, PersistentDataType.STRING, id);
        });
        return item;
    }

    /** The ID the item carries, or empty if it's some other item. */
    public Optional<String> idOf(ItemStack item) {
        if (item.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(item.getPersistentDataContainer().get(this.key, PersistentDataType.STRING));
    }

    // Minecraft renders custom names and lore in italic unless told otherwise
    private static Component withoutItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
