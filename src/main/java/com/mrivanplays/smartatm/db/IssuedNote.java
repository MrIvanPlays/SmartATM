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
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/** A banknote which has been withdrawn, but not yet deposited. */
@DatabaseTable(tableName = "issued_notes")
@Getter
@Accessors(fluent = true)
@NoArgsConstructor(access = AccessLevel.PACKAGE) // required by ORMLite
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public final class IssuedNote {

    @DatabaseField(id = true)
    private String serial;

    @DatabaseField(canBeNull = false)
    private long value;
}
