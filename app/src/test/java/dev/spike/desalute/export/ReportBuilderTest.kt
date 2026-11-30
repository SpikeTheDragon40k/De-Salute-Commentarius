package dev.spike.desalute.export

import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportBuilderTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.parse("2026-11-04") // week 45

    private fun entry(
        at: String,
        g: Int?,
        s: Int?,
        d: Int?,
        p: Int?,
        context: GlucoseContext = GlucoseContext.FASTING,
    ) = EntryWithReadings(
        Entry(
            measuredAt = LocalDateTime.parse(at).atZone(rome).toInstant().toEpochMilli(),
            zoneId = rome.id, systolic = s, diastolic = d, pulse = p, note = null, createdAt = 0, updatedAt = 0, weightGrams = if (s != null) 70_000 else null,
        ),
        listOfNotNull(g?.let { GlucoseReading(context = context, valueMgDl = it) }),
    )

    // Weeks 41 and 43 have entries; 42 and 44 are missed.
    private val all = listOf(
        entry("2026-10-05T08:00", 90, 120, 80, 60),
        entry("2026-10-22T08:00", 101, 131, 85, 71),
    )

    private fun describe(m: ReportModel) = m.rows.map {
        when (it) {
            is ReportRow.EntryRow -> "e${it.at.toLocalDate()}"
            is ReportRow.MissedRow -> "w${it.week.number}"
        }
    }

    @Test
    fun allTimeOldestFirstWithMissedWeeks() {
        val m = ReportBuilder.build(all, DateRange(null, today), today)
        assertEquals(listOf("e2026-10-05", "w42", "e2026-10-22", "w44"), describe(m))
        assertEquals(2, m.entryCount)
        assertEquals(2, m.missedWeeks)
    }

    @Test
    fun averagesAreRounded() {
        val a = ReportBuilder.build(all, DateRange(null, today), today).averages!!
        assertEquals(96, a.fastingGlucose) // 95.5 rounds half up
        assertEquals(126, a.systolic) // 125.5
        assertEquals(83, a.diastolic) // 82.5
        assertEquals(66, a.pulse) // 65.5
    }

    @Test
    fun rangeLimitsEntriesAndMissedWeeks() {
        val m = ReportBuilder.build(all, DateRange(LocalDate.parse("2026-10-20"), today), today)
        assertEquals(listOf("e2026-10-22", "w44"), describe(m))
        assertEquals(1, m.entryCount)
        assertEquals(1, m.missedWeeks)
    }

    @Test
    fun emptyRangeHasNoAverages() {
        val m = ReportBuilder.build(all, DateRange(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-02-01")), today)
        assertEquals(0, m.entryCount)
        assertNull(m.averages)
    }

    @Test
    fun presets() {
        val t = LocalDate.parse("2026-11-27")
        assertEquals(DateRange(LocalDate.parse("2026-08-28"), t), DateRange.of(RangePreset.LAST_3_MONTHS, t, t, t))
        assertEquals(DateRange(LocalDate.parse("2025-11-28"), t), DateRange.of(RangePreset.LAST_YEAR, t, t, t))
        assertEquals(DateRange(null, t), DateRange.of(RangePreset.ALL, t, t, t))
        val a = LocalDate.parse("2026-01-10")
        assertEquals(DateRange(a, t), DateRange.of(RangePreset.CUSTOM, t, t, a)) // swapped if reversed
    }

    @Test
    fun partialEntriesAreListedAndAveragedSeparately() {
        val withPartial = all + listOf(
            entry("2026-10-13T20:00", 180, null, null, null, GlucoseContext.POST_MEAL), // week 42, glucose only
            entry("2026-10-28T08:00", null, 150, 95, 80), // week 44, pressure only
        )
        val m = ReportBuilder.build(withPartial, DateRange(null, today), today)
        // Weeks 42 and 44 stay missed: their entries are not complete.
        assertEquals(listOf("e2026-10-05", "e2026-10-13", "w42", "e2026-10-22", "e2026-10-28", "w44"), describe(m))
        assertEquals(4, m.entryCount)
        val a = m.averages!!
        assertEquals(96, a.fastingGlucose) // the after-meal 180 is not part of the fasting average
        assertEquals(134, a.systolic) // (120 + 131 + 150) / 3 = 133.67
        assertEquals(87, a.diastolic) // (80 + 85 + 95) / 3 = 86.67
        assertEquals(70, a.pulse) // (60 + 71 + 80) / 3 = 70.33
    }

    @Test
    fun weightIsAveragedToTheNearest100Grams() {
        val withWeights = listOf(
            all[0].let { it.copy(entry = it.entry.copy(weightGrams = 72_400)) },
            all[1].let { it.copy(entry = it.entry.copy(weightGrams = 72_700)) },
        )
        val a = ReportBuilder.build(withWeights, DateRange(null, today), today).averages!!
        assertEquals(72_600, a.weightGrams) // 72 550 rounds up
    }
}
