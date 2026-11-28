package dev.spike.desalute.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissedWeeksTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun noEntriesNoMissedWeeks() {
        assertTrue(MissedWeeks.compute(emptyList(), d("2026-11-27")).isEmpty())
    }

    @Test
    fun currentWeekIsNeverMissed() {
        // Entry on Mon 2026-11-16 (week 47); today Fri 2026-11-27 (week 48): week 47 is covered,
        // week 48 is still in progress.
        assertTrue(MissedWeeks.compute(listOf(d("2026-11-16")), d("2026-11-27")).isEmpty())
    }

    @Test
    fun gapsBetweenEntriesAndAfterLastEntry() {
        val missed = MissedWeeks.compute(
            listOf(d("2026-10-05"), d("2026-10-22")), // weeks 41 and 43
            d("2026-11-04"), // week 45
        )
        // Missed: 44 (last completed), 42. Newest first.
        assertEquals(listOf(44, 42), missed.map { it.number })
        assertEquals(d("2026-10-26"), missed.first().monday)
    }

    @Test
    fun twoEntriesInOneWeekCoverIt() {
        val missed = MissedWeeks.compute(listOf(d("2026-11-02"), d("2026-11-08")), d("2026-11-10"))
        assertTrue(missed.isEmpty())
    }

    @Test
    fun weeksAcrossNewYearUseIsoNumbering() {
        // 2026 has ISO week 53 (Mon 2026-12-28 to Sun 2027-01-03).
        val missed = MissedWeeks.compute(listOf(d("2026-12-21")), d("2027-01-12"))
        assertEquals(listOf(1 to 2027, 53 to 2026), missed.map { it.number to it.weekBasedYear })
    }

    @Test
    fun sundayAndMondayBelongToDifferentWeeks() {
        assertEquals(d("2026-11-16"), IsoWeek.of(d("2026-11-22")).monday)
        assertEquals(d("2026-11-23"), IsoWeek.of(d("2026-11-23")).monday)
    }

    @Test
    fun partialEntriesStartTheCountButDoNotCoverAWeek() {
        // Only a glucose reading in week 45, a complete entry in week 47; today is in week 48.
        val missed = MissedWeeks.compute(
            coveredDates = listOf(d("2026-11-16")),
            today = d("2026-11-27"),
            since = d("2026-11-03"),
        )
        assertEquals(listOf(46, 45), missed.map { it.number })
    }
}
