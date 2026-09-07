package com.example.calorietracker.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconCatalogTest {
    @Test
    fun catalogContainsFiveUniqueStableIcons() {
        assertEquals(5, LauncherIcon.entries.size)
        assertEquals(5, LauncherIcon.entries.map { it.id }.toSet().size)
        assertEquals(5, LauncherIcon.entries.map { it.aliasName }.toSet().size)
    }

    @Test
    fun defaultAndStableIdParsingAreDeterministic() {
        assertSame(LauncherIcon.CAT_JOURNAL, LauncherIcon.default)
        assertSame(LauncherIcon.RETRO_ANIME, LauncherIcon.fromId("retro_anime"))
        assertNull(LauncherIcon.fromId("missing"))
    }

    @Test
    fun everyAliasIsProjectRelative() {
        assertTrue(LauncherIcon.entries.all { it.aliasName.startsWith(".launcher.") })
    }
}
