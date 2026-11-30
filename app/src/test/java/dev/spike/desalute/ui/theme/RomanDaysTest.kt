package dev.spike.desalute.ui.theme

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomanDaysTest {
    @Test
    fun onlyTheFifteenthOfMarch() {
        assertTrue(RomanDays.isIdesOfMarch(LocalDate.parse("2027-03-15")))
        assertTrue(RomanDays.isIdesOfMarch(LocalDate.parse("2030-03-15")))
        assertFalse(RomanDays.isIdesOfMarch(LocalDate.parse("2027-03-14")))
        assertFalse(RomanDays.isIdesOfMarch(LocalDate.parse("2027-05-15"))) // Ides of May: not the famous one
    }
}
