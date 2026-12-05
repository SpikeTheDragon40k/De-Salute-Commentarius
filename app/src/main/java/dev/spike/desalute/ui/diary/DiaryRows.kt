package dev.spike.desalute.ui.diary

import dev.spike.desalute.data.Completeness
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.IsoWeek
import dev.spike.desalute.data.MissedWeeks
import dev.spike.desalute.data.RequiredMeasure
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface DiaryRow {
    data class EntryRow(val item: EntryWithReadings, val at: ZonedDateTime) : DiaryRow

    data class MissedRow(val week: IsoWeek) : DiaryRow
}

/** Entries and missed weeks merged into one list, newest first. */
fun buildDiaryRows(
    entries: List<EntryWithReadings>,
    today: LocalDate,
    required: Set<RequiredMeasure> = Completeness.ALL,
): List<DiaryRow> {
    val entryRows = entries.map { item ->
        val zone = runCatching { ZoneId.of(item.entry.zoneId) }.getOrDefault(ZoneId.systemDefault())
        DiaryRow.EntryRow(item, Instant.ofEpochMilli(item.entry.measuredAt).atZone(zone))
    }
    // Nothing required: every measurement is optional and no week is ever missed.
    val missed = if (required.isEmpty()) {
        emptyList()
    } else {
        MissedWeeks.compute(
            coveredDates = Completeness.coveredDates(entries, required),
            today = today,
            since = entryRows.minOfOrNull { it.at.toLocalDate() },
        ).map { DiaryRow.MissedRow(it) }
    }

    // A missed week sorts as if it were dated on its Sunday: after every earlier week's entries,
    // before every later week's.
    fun sortKey(row: DiaryRow): Pair<LocalDate, Long> = when (row) {
        is DiaryRow.EntryRow -> row.at.toLocalDate() to row.item.entry.measuredAt
        is DiaryRow.MissedRow -> row.week.sunday to Long.MAX_VALUE
    }
    return (entryRows + missed).sortedWith(
        compareByDescending<DiaryRow> { sortKey(it).first }.thenByDescending { sortKey(it).second },
    )
}
