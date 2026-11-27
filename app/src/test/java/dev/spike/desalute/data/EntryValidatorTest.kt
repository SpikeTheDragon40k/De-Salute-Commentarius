package dev.spike.desalute.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryValidatorTest {
    private val now = Instant.parse("2026-11-27T10:00:00Z")

    private fun input(
        glucose: String = "95",
        systolic: String = "130",
        diastolic: String = "85",
        pulse: String = "70",
        note: String = "",
        at: Instant = now,
    ) = EntryInput(at, glucose, systolic, diastolic, pulse, note)

    private fun errors(i: EntryInput) =
        (EntryValidator.validate(i, now) as ValidationResult.Invalid).errors

    @Test
    fun validEntry() {
        val r = EntryValidator.validate(input(note = "  after a walk  "), now) as ValidationResult.Valid
        assertEquals(ValidEntry(now, 95, 130, 85, 70, "after a walk"), r.entry)
    }

    @Test
    fun blankNoteBecomesNull() {
        val r = EntryValidator.validate(input(note = "   "), now) as ValidationResult.Valid
        assertNull(r.entry.note)
    }

    @Test
    fun boundsAreInclusive() {
        for ((g, s, d, p) in listOf(listOf("20", "60", "30", "30"), listOf("600", "260", "160", "220"))) {
            val r = EntryValidator.validate(input(g, s, d, p), now)
            assertTrue("$g $s $d $p -> $r", r is ValidationResult.Valid)
        }
    }

    @Test
    fun outOfRangeValues() {
        val e = errors(input(glucose = "19", systolic = "261", diastolic = "29", pulse = "221"))
        assertEquals(FieldError.OutOfRange(20, 600), e[EntryField.GLUCOSE])
        assertEquals(FieldError.OutOfRange(60, 260), e[EntryField.SYSTOLIC])
        assertEquals(FieldError.OutOfRange(30, 160), e[EntryField.DIASTOLIC])
        assertEquals(FieldError.OutOfRange(30, 220), e[EntryField.PULSE])
    }

    @Test
    fun requiredFields() {
        val e = errors(input(glucose = "", systolic = " ", diastolic = "", pulse = ""))
        assertEquals(4, e.size)
        assertTrue(e.values.all { it == FieldError.Required })
    }

    @Test
    fun nonNumbersAreRejected() {
        for (bad in listOf("9.5", "-90", "1e2", "abc", "9 5", "99999999999")) {
            assertEquals(bad, FieldError.NotANumber, errors(input(glucose = bad))[EntryField.GLUCOSE])
        }
    }

    @Test
    fun diastolicMustBeBelowSystolic() {
        assertEquals(FieldError.DiastolicNotBelowSystolic, errors(input(systolic = "120", diastolic = "120"))[EntryField.DIASTOLIC])
        assertEquals(FieldError.DiastolicNotBelowSystolic, errors(input(systolic = "100", diastolic = "110"))[EntryField.DIASTOLIC])
    }

    @Test
    fun noteLength() {
        assertTrue(EntryValidator.validate(input(note = "a".repeat(500)), now) is ValidationResult.Valid)
        assertEquals(FieldError.TooLong(500), errors(input(note = "a".repeat(501)))[EntryField.NOTE])
    }

    @Test
    fun futureDateIsRejected() {
        assertEquals(FieldError.InFuture, errors(input(at = now.plusSeconds(60)))[EntryField.DATE])
        assertTrue(EntryValidator.validate(input(at = now.minusSeconds(86_400 * 400L)), now) is ValidationResult.Valid)
    }
}
