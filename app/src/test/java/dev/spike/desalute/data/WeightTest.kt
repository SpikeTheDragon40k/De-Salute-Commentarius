package dev.spike.desalute.data

import java.time.Instant
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightTest {
    @Test
    fun parsesCommaPointAndWholeKilos() {
        assertEquals(72_400, Weight.parseGrams("72,4"))
        assertEquals(72_400, Weight.parseGrams("72.4"))
        assertEquals(72_000, Weight.parseGrams(" 72 "))
        assertEquals(105_000, Weight.parseGrams("105,0"))
    }

    @Test
    fun rejectsAnythingElse() {
        for (bad in listOf("", "72,45", "72.", ",4", "-70", "1e2", "72 4", "abc", "1000", "72,4kg")) {
            assertNull(bad, Weight.parseGrams(bad))
        }
    }

    @Test
    fun formatsInTheLocaleStyle() {
        assertEquals("72,4", Weight.format(72_400, Locale.ITALIAN))
        assertEquals("72.4", Weight.format(72_400, Locale.ENGLISH))
        assertEquals("105.0", Weight.format(105_000, Locale.ENGLISH))
        assertEquals("1200.0", Weight.format(1_200_000, Locale.ENGLISH)) // no thousands separator
    }

    private val now = Instant.parse("2026-11-30T10:00:00Z")

    private fun validate(weight: String, glucose: String = "", sys: String = "", dia: String = "", pulse: String = "") =
        EntryValidator.validate(EntryInput(now, glucose, GlucoseContext.FASTING, sys, dia, pulse, "", weight), now)

    @Test
    fun weightAloneIsAValidEntry() {
        val v = (validate("72,4") as ValidationResult.Valid).entry
        assertEquals(72_400, v.weightGrams)
        assertNull(v.glucoseMgDl)
        assertNull(v.bloodPressure)
    }

    @Test
    fun weightRangeAndFormatErrors() {
        assertEquals(FieldError.OutOfRange(20, 350), (validate("19,9") as ValidationResult.Invalid).errors[EntryField.WEIGHT])
        assertEquals(FieldError.OutOfRange(20, 350), (validate("350,1") as ValidationResult.Invalid).errors[EntryField.WEIGHT])
        assertEquals(FieldError.NotANumber, (validate("72,45") as ValidationResult.Invalid).errors[EntryField.WEIGHT])
        assertTrue(validate("20") is ValidationResult.Valid)
        assertTrue(validate("350") is ValidationResult.Valid)
    }

    @Test
    fun emptyWeightIsFineWithOtherValues() {
        val v = (validate("", glucose = "95") as ValidationResult.Valid).entry
        assertNull(v.weightGrams)
    }
}
