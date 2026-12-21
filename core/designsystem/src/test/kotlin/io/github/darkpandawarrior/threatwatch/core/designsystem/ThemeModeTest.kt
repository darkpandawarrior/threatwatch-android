package io.github.darkpandawarrior.threatwatch.core.designsystem

import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeModeTest {
    @Test
    fun darkIsTheDefault() = assertEquals(ThemeMode.Dark, ThemeMode.Default)

    @Test
    fun explicitModesIgnoreTheSystem() {
        assertTrue(ThemeMode.Dark.isDark(systemDark = false))
        assertFalse(ThemeMode.Light.isDark(systemDark = true))
    }

    @Test
    fun systemFollowsTheSystem() {
        assertTrue(ThemeMode.System.isDark(systemDark = true))
        assertFalse(ThemeMode.System.isDark(systemDark = false))
    }

    @Test
    fun aMissingOrUnknownStoredNameFallsBackToDark() {
        assertEquals(ThemeMode.Dark, ThemeMode.fromName(null))
        assertEquals(ThemeMode.Dark, ThemeMode.fromName("Sepia"))
        assertEquals(ThemeMode.Light, ThemeMode.fromName("Light"))
    }
}
