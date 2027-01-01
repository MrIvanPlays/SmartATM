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

package com.mrivanplays.smartatm.note;

/**
 * @param amount the money deposited
 */
public record DepositResult(Status status, long amount) {

    public enum Status {
        SUCCESS,
        NO_BANKNOTES,
        /** Some banknotes are most likely duped and were given back. The rest, if any, were deposited. */
        INVALID_BANKNOTES,
        /** Another withdrawal or deposit of the player is still in progress */
        BUSY,
        /** Something went wrong; details are in the console */
        ERROR
    }
}
