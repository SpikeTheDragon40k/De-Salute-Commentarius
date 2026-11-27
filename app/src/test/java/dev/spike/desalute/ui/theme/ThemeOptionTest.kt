package dev.spike.desalute.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeOptionTest {
    @Test
    fun systemFollowsDarkMode() {
        assertEquals(Palette.DARK, ThemeOption.SYSTEM.resolve(systemInDarkTheme = true))
        assertEquals(Palette.LIGHT, ThemeOption.SYSTEM.resolve(systemInDarkTheme = false))
    }

    @Test
    fun explicitChoicesIgnoreSystem() {
        for (dark in listOf(true, false)) {
            assertEquals(Palette.LIGHT, ThemeOption.LIGHT.resolve(dark))
            assertEquals(Palette.DARK, ThemeOption.DARK.resolve(dark))
            assertEquals(Palette.DRACULA, ThemeOption.DRACULA.resolve(dark))
        }
    }

    @Test
    fun draculaIsDark() {
        assertTrue(Palette.DRACULA.isDark)
    }
}
