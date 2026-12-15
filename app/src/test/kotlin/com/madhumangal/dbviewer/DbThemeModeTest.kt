/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DbThemeModeTest {

    @Test
    fun `theme prefs persist all 5 modes`() {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals(DbThemeMode.MATERIAL_YOU, DbThemePrefs.load(ctx))
        for (mode in DbThemeMode.entries) {
            DbThemePrefs.save(ctx, mode)
            assertEquals(mode, DbThemePrefs.load(ctx))
        }
    }
}
