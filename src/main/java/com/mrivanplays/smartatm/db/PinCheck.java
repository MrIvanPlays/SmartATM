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

import java.util.UUID;

/**
 * @param owner the owner of the card, null unless the status is {@link Status#CORRECT}
 */
public record PinCheck(Status status, UUID owner) {

    public enum Status {
        CORRECT,
        WRONG_PIN,
        /** Too many wrong PINs */
        BLOCKED,
        /** Only the owner may use the card, and this isn't them */
        NOT_OWNER,
        /** Replaced by a newer card */
        INVALID_CARD
    }
}
