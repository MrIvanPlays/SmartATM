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

public enum WithdrawResult {
    SUCCESS,
    INVALID_AMOUNT,
    INSUFFICIENT_FUNDS,
    INVENTORY_FULL,
    /** Another withdrawal or deposit of the player is still in progress */
    BUSY,
    /** The player left or died before they could get the banknote. They weren't charged. */
    PLAYER_UNAVAILABLE,
    /** Something went wrong; details are in the console */
    ERROR
}
