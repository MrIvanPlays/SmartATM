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

package com.mrivanplays.smartatm.db;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** A player's bank card. Each player has at most one, ordering another replaces it. */
@DatabaseTable(tableName = "cards")
@NoArgsConstructor(access = AccessLevel.PACKAGE) // required by ORMLite
final class Card {

    private static final SecureRandom RANDOM = new SecureRandom();

    @DatabaseField(id = true)
    UUID owner;

    @DatabaseField(canBeNull = false, unique = true)
    String cardId;

    @DatabaseField(canBeNull = false)
    private String pinSalt;

    @DatabaseField(canBeNull = false)
    private String pinHash;

    @DatabaseField(canBeNull = false)
    int failedAttempts;

    Card(UUID owner, String pin) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        this.owner = owner;
        this.cardId = UUID.randomUUID().toString();
        this.pinSalt = HexFormat.of().formatHex(salt);
        this.pinHash = HexFormat.of().formatHex(hash(pin, salt));
    }

    boolean matches(String pin) {
        HexFormat hex = HexFormat.of();
        return MessageDigest.isEqual(hex.parseHex(this.pinHash), hash(pin, hex.parseHex(this.pinSalt)));
    }

    // There are only 10 000 PINs, so this just keeps them from being read off the database.
    // What stops guessing is the limit of failed attempts.
    private static byte[] hash(String pin, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 100_000, 256))
                    .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
