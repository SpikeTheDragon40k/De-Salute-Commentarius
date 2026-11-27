package dev.spike.desalute.export

import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.IsoWeek
import dev.spike.desalute.data.MissedWeeks
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/** Plain data for one report, oldest first; drawn by [PdfReportWriter], written by [CsvWriter]. */
data class ReportModel(
    val range: DateRange,
    val rows: List<ReportRow>,
    val entryCount: Int,
    val missedWeeks: Int,
    val averages: Averages?,
) {
    val entries: List<ReportRow.EntryRow> get() = rows.filterIsInstance<ReportRow.EntryRow>()
}

sealed interface ReportRow {
    data class EntryRow(
        val at: ZonedDateTime,
        val glucose: Int?,
        val systolic: Int,
        val diastolic: Int,
        val pulse: Int,
        val note: String?,
    ) : ReportRow

    data class MissedRow(val week: IsoWeek) : ReportRow
}

data class Averages(val glucose: Int?, val systolic: Int, val diastolic: Int, val pulse: Int)

object ReportBuilder {
    fun build(all: List<EntryWithReadings>, range: DateRange, today: LocalDate): ReportModel {
        val allRows = all.map { item ->
            val zone = runCatching { ZoneId.of(item.entry.zoneId) }.getOrDefault(ZoneId.systemDefault())
            val e = item.entry
            ReportRow.EntryRow(
                at = Instant.ofEpochMilli(e.measuredAt).atZone(zone),
                glucose = item.fastingGlucose?.valueMgDl,
                systolic = e.systolic,
                diastolic = e.diastolic,
                pulse = e.pulse,
                note = e.note,
            )
        }
        val inRange = allRows.filter { range.contains(it.at.toLocalDate()) }
        val missed = MissedWeeks.compute(allRows.map { it.at.toLocalDate() }, today)
            .filter { week -> range.contains(week.monday) || range.contains(week.sunday) }
            .map { ReportRow.MissedRow(it) }
        // Oldest first; a missed week sorts as if dated on its Sunday, entries of a day by time.
        val rows = (inRange + missed).sortedWith(
            compareBy<ReportRow> {
                when (it) {
                    is ReportRow.EntryRow -> it.at.toLocalDate()
                    is ReportRow.MissedRow -> it.week.sunday
                }
            }.thenBy { if (it is ReportRow.EntryRow) it.at.toInstant().toEpochMilli() else Long.MAX_VALUE },
        )
        return ReportModel(
            range = range,
            rows = rows,
            entryCount = inRange.size,
            missedWeeks = missed.size,
            averages = averages(inRange),
        )
    }

    private fun averages(rows: List<ReportRow.EntryRow>): Averages? {
        if (rows.isEmpty()) return null
        val glucose = rows.mapNotNull { it.glucose }
        return Averages(
            glucose = if (glucose.isEmpty()) null else glucose.average().roundToInt(),
            systolic = rows.map { it.systolic }.average().roundToInt(),
            diastolic = rows.map { it.diastolic }.average().roundToInt(),
            pulse = rows.map { it.pulse }.average().roundToInt(),
        )
    }
}
