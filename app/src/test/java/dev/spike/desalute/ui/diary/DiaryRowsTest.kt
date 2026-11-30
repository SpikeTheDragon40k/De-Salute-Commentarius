package dev.spike.desalute.ui.diary

import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DiaryRowsTest {
    private val rome = ZoneId.of("Europe/Rome")

    private fun entry(id: Long, at: String, zone: ZoneId = rome, complete: Boolean = true) = EntryWithReadings(
        Entry(
            id = id,
            measuredAt = LocalDateTime.parse(at).atZone(zone).toInstant().toEpochMilli(),
            zoneId = zone.id, systolic = 120, diastolic = 80, pulse = 60, note = null,
            createdAt = 0, updatedAt = 0, weightGrams = if (complete) 72_000 else null,
        ),
        if (complete) listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 90)) else emptyList(),
    )

    private fun describe(rows: List<DiaryRow>) = rows.map {
        when (it) {
            is DiaryRow.EntryRow -> "e${it.item.entry.id}"
            is DiaryRow.MissedRow -> "w${it.week.number}"
        }
    }

    @Test
    fun missedWeeksAreInterleavedNewestFirst() {
        val rows = buildDiaryRows(
            listOf(entry(1, "2026-10-05T08:00"), entry(2, "2026-10-22T08:00"), entry(3, "2026-10-23T09:00")),
            LocalDate.parse("2026-11-04"),
        )
        assertEquals(listOf("w44", "e3", "e2", "w42", "e1"), describe(rows))
    }

    @Test
    fun entryDateUsesItsOwnTimeZone() {
        // 23:30 on Sunday in Rome is already Monday in Tokyo: it must count for the Rome week.
        val rows = buildDiaryRows(listOf(entry(1, "2026-11-22T23:30")), LocalDate.parse("2026-11-25"))
        val row = rows.single() as DiaryRow.EntryRow
        assertEquals(LocalDate.parse("2026-11-22"), row.at.toLocalDate())
    }

    @Test
    fun weekWithOnlyAPartialEntryIsStillMissed() {
        // Week 42 has only a blood-pressure entry: it is listed and the week is also marked missed.
        val rows = buildDiaryRows(
            listOf(entry(1, "2026-10-05T08:00"), entry(2, "2026-10-14T08:00", complete = false), entry(3, "2026-10-22T08:00")),
            LocalDate.parse("2026-10-28"),
        )
        assertEquals(listOf("e3", "w42", "e2", "e1"), describe(rows))
    }
}
