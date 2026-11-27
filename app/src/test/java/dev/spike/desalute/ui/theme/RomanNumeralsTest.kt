package dev.spike.desalute.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class RomanNumeralsTest {
    @Test
    fun weekNumbers() {
        val expected = mapOf(1 to "I", 4 to "IV", 9 to "IX", 14 to "XIV", 40 to "XL", 47 to "XLVII", 49 to "XLIX", 53 to "LIII")
        expected.forEach { (n, r) -> assertEquals(r, RomanNumerals.of(n)) }
    }

    @Test
    fun largeAndOutOfRange() {
        assertEquals("MMXXVI", RomanNumerals.of(2026))
        assertEquals("MMMCMXCIX", RomanNumerals.of(3999))
        assertEquals("0", RomanNumerals.of(0))
        assertEquals("4000", RomanNumerals.of(4000))
    }

    @Test
    fun romanusOnlyListedWhenUnlocked() {
        assertEquals(false, ThemeOption.ROMANUS in ThemeOption.available(romanusUnlocked = false))
        assertEquals(true, ThemeOption.ROMANUS in ThemeOption.available(romanusUnlocked = true))
        assertEquals(Palette.ROMANUS, ThemeOption.ROMANUS.resolve(systemInDarkTheme = true))
    }
}
