package dev.spike.desalute.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekProgressTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.parse("2026-11-30") // Monday, week 49

    private fun entry(at: String, glucose: Int? = 95, context: GlucoseContext = GlucoseContext.FASTING, bp: Boolean = true) =
        EntryWithReadings(
            Entry(
                measuredAt = LocalDateTime.parse(at).atZone(rome).toInstant().toEpochMilli(),
                zoneId = rome.id,
                systolic = if (bp) 130 else null, diastolic = if (bp) 85 else null, pulse = if (bp) 70 else null,
                note = null, createdAt = 0, updatedAt = 0, weightGrams = if (bp) 72_000 else null,
            ),
            listOfNotNull(glucose?.let { GlucoseReading(context = context, valueMgDl = it) }),
        )

    @Test
    fun notStartedWhenOnlyLastWeekHasEntries() {
        val p = WeekProgress.of(listOf(entry("2026-11-29T08:00")), today) // Sunday of week 48
        assertEquals(WeekProgress.State.NOT_STARTED, p?.state)
        assertEquals(49, p?.week?.number)
    }

    @Test
    fun doneWithACompleteEntryThisWeek() {
        assertEquals(WeekProgress.State.DONE, WeekProgress.of(listOf(entry("2026-11-30T07:30")), today)?.state)
    }

    @Test
    fun partialEntriesOnDifferentDaysDoNotMakeTheWeekDone() {
        val p = WeekProgress.of(
            listOf(entry("2026-11-30T07:30", bp = false), entry("2026-12-01T19:00", glucose = null)),
            today,
        )
        assertEquals(WeekProgress.State.PARTIAL, p?.state)
    }

    @Test
    fun partialEntriesOnTheSameDayAddUp() {
        val p = WeekProgress.of(
            listOf(entry("2026-11-30T07:30", bp = false), entry("2026-11-30T19:00", glucose = null)),
            today,
        )
        assertEquals(WeekProgress.State.DONE, p?.state)
    }

    @Test
    fun nonFastingGlucoseWithPressureIsPartial() {
        val p = WeekProgress.of(listOf(entry("2026-11-30T13:00", context = GlucoseContext.POST_MEAL)), today)
        assertEquals(WeekProgress.State.PARTIAL, p?.state)
    }

    @Test
    fun lastValuesPickTheNewestOfEachKind() {
        val last = LastValues.of(
            listOf(
                entry("2026-11-20T08:00", glucose = 90),
                entry("2026-11-25T08:00", glucose = 140, context = GlucoseContext.POST_MEAL, bp = false),
                entry("2026-11-22T08:00", glucose = null),
            ),
        )
        assertEquals(140, last.glucose?.valueMgDl)
        assertEquals(GlucoseContext.POST_MEAL, last.glucose?.context)
        assertEquals(BloodPressure(130, 85, 70), last.bloodPressure)
    }

    @Test
    fun noEntriesNoHints() {
        val last = LastValues.of(emptyList())
        assertNull(last.glucose)
        assertNull(last.bloodPressure)
    }

    @Test
    fun withoutWeightTheWeekIsNotComplete() {
        val noWeight = entry("2026-11-30T07:30").let { it.copy(entry = it.entry.copy(weightGrams = null)) }
        assertEquals(WeekProgress.State.PARTIAL, WeekProgress.of(listOf(noWeight), today)?.state)
    }

    @Test
    fun lastWeightIsTheNewestOne() {
        val a = entry("2026-11-20T08:00").let { it.copy(entry = it.entry.copy(weightGrams = 71_000)) }
        val b = entry("2026-11-25T08:00").let { it.copy(entry = it.entry.copy(weightGrams = 72_400)) }
        assertEquals(72_400, LastValues.of(listOf(a, b)).weightGrams)
    }
}
