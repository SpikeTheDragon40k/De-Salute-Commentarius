package dev.spike.desalute.data

import dev.spike.desalute.data.RequiredMeasure.BLOOD_PRESSURE
import dev.spike.desalute.data.RequiredMeasure.FASTING_GLUCOSE
import dev.spike.desalute.data.RequiredMeasure.WEIGHT
import dev.spike.desalute.export.DateRange
import dev.spike.desalute.export.ReportBuilder
import dev.spike.desalute.ui.diary.DiaryRow
import dev.spike.desalute.ui.diary.buildDiaryRows
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompletenessTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.parse("2026-12-02") // Wednesday, week 49

    /** One entry with only the given measurements. */
    private fun entry(
        at: String,
        glucose: GlucoseContext? = null,
        bp: Boolean = false,
        weight: Boolean = false,
    ) = EntryWithReadings(
        Entry(
            measuredAt = LocalDateTime.parse(at).atZone(rome).toInstant().toEpochMilli(),
            zoneId = rome.id,
            systolic = if (bp) 130 else null, diastolic = if (bp) 85 else null, pulse = if (bp) 70 else null,
            note = null, createdAt = 0, updatedAt = 0, weightGrams = if (weight) 72_000 else null,
        ),
        listOfNotNull(glucose?.let { GlucoseReading(context = it, valueMgDl = 95) }),
    )

    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun oneEntryWithEverythingCoversItsDay() {
        val e = entry("2026-11-23T08:00", GlucoseContext.FASTING, bp = true, weight = true)
        assertEquals(setOf(d("2026-11-23")), Completeness.coveredDates(listOf(e), Completeness.ALL))
    }

    @Test
    fun severalEntriesOnTheSameDayAddUp() {
        val day = listOf(
            entry("2026-11-23T07:00", GlucoseContext.FASTING),
            entry("2026-11-23T08:00", bp = true),
            entry("2026-11-23T21:00", weight = true),
        )
        assertEquals(setOf(d("2026-11-23")), Completeness.coveredDates(day, Completeness.ALL))
    }

    @Test
    fun measurementsOnDifferentDaysDoNotAddUp() {
        val week = listOf(
            entry("2026-11-23T07:00", GlucoseContext.FASTING, bp = true),
            entry("2026-11-25T08:00", weight = true),
        )
        assertEquals(emptySet<LocalDate>(), Completeness.coveredDates(week, Completeness.ALL))
        assertEquals(listOf(WEIGHT), Completeness.missingOn(week, d("2026-11-23"), Completeness.ALL))
    }

    @Test
    fun onlyTheRequiredOnesMatter() {
        val weightOnly = listOf(entry("2026-11-25T08:00", weight = true))
        assertEquals(setOf(d("2026-11-25")), Completeness.coveredDates(weightOnly, setOf(WEIGHT)))
        assertEquals(emptySet<LocalDate>(), Completeness.coveredDates(weightOnly, setOf(WEIGHT, BLOOD_PRESSURE)))
    }

    @Test
    fun requiredGlucoseMustBeFasting() {
        val afterMeal = listOf(entry("2026-11-25T13:00", GlucoseContext.POST_MEAL))
        assertEquals(emptySet<LocalDate>(), Completeness.coveredDates(afterMeal, setOf(FASTING_GLUCOSE)))
    }

    @Test
    fun nothingRequiredMeansNoMissedWeeksAndNoWeeklyGoal() {
        val entries = listOf(entry("2026-11-02T08:00", weight = true), entry("2026-11-30T08:00", bp = true))
        assertEquals(emptySet<LocalDate>(), Completeness.coveredDates(entries, emptySet()))
        val rows = buildDiaryRows(entries, today, emptySet())
        assertEquals(0, rows.count { it is DiaryRow.MissedRow })
        assertNull(WeekProgress.of(entries, today, emptySet()))
        assertEquals(0, ReportBuilder.build(entries, DateRange(null, today), today, emptySet()).missedWeeks)
    }

    @Test
    fun missedWeeksFollowTheChoice() {
        // Weeks 45-48: weight every week, blood pressure only in week 46.
        val entries = listOf(
            entry("2026-11-02T08:00", weight = true),
            entry("2026-11-09T08:00", bp = true, weight = true),
            entry("2026-11-16T08:00", weight = true),
            entry("2026-11-23T08:00", weight = true),
        )
        assertEquals(0, buildDiaryRows(entries, today, setOf(WEIGHT)).count { it is DiaryRow.MissedRow })
        val missed = buildDiaryRows(entries, today, setOf(WEIGHT, BLOOD_PRESSURE)).filterIsInstance<DiaryRow.MissedRow>()
        assertEquals(listOf(48, 47, 45), missed.map { it.week.number })
        assertEquals(3, ReportBuilder.build(entries, DateRange(null, today), today, setOf(WEIGHT, BLOOD_PRESSURE)).missedWeeks)
    }

    @Test
    fun thisWeekIsDoneOncePartsOfOneDayAddUp() {
        val required = setOf(FASTING_GLUCOSE, WEIGHT)
        val morning = entry("2026-12-01T07:00", GlucoseContext.FASTING)
        assertEquals(WeekProgress.State.PARTIAL, WeekProgress.of(listOf(morning), today, required)?.state)
        val evening = entry("2026-12-01T20:00", weight = true)
        assertEquals(WeekProgress.State.DONE, WeekProgress.of(listOf(morning, evening), today, required)?.state)
    }
}
