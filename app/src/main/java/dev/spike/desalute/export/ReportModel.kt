package dev.spike.desalute.export

import dev.spike.desalute.data.Completeness
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.IsoWeek
import dev.spike.desalute.data.MissedWeeks
import dev.spike.desalute.data.RequiredMeasure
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
        val glucoseContext: GlucoseContext?,
        val systolic: Int?,
        val diastolic: Int?,
        val pulse: Int?,
        val note: String?,
        val weightGrams: Int? = null,
    ) : ReportRow

    data class MissedRow(val week: IsoWeek) : ReportRow
}

/** Glucose averages fasting readings only; the others average the entries that have them. */
data class Averages(
    val fastingGlucose: Int?,
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    /** Grams, rounded to 100 g like stored weights. */
    val weightGrams: Int? = null,
)

object ReportBuilder {
    fun build(
        all: List<EntryWithReadings>,
        range: DateRange,
        today: LocalDate,
        required: Set<RequiredMeasure> = Completeness.ALL,
    ): ReportModel {
        val allRows = all.map { item ->
            val zone = runCatching { ZoneId.of(item.entry.zoneId) }.getOrDefault(ZoneId.systemDefault())
            val e = item.entry
            ReportRow.EntryRow(
                at = Instant.ofEpochMilli(e.measuredAt).atZone(zone),
                glucose = item.glucose?.valueMgDl,
                glucoseContext = item.glucose?.context,
                systolic = e.systolic,
                diastolic = e.diastolic,
                pulse = e.pulse,
                note = e.note,
                weightGrams = e.weightGrams,
            )
        }
        val inRange = allRows.filter { range.contains(it.at.toLocalDate()) }
        val missed = if (required.isEmpty()) emptyList() else MissedWeeks.compute(
            coveredDates = Completeness.coveredDates(all, required),
            today = today,
            since = allRows.minOfOrNull { it.at.toLocalDate() },
        )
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
        fun List<Int>.avg() = if (isEmpty()) null else average().roundToInt()
        val pressure = rows.filter { it.systolic != null }
        return Averages(
            fastingGlucose = rows.filter { it.glucoseContext == GlucoseContext.FASTING }.mapNotNull { it.glucose }.avg(),
            systolic = pressure.mapNotNull { it.systolic }.avg(),
            diastolic = pressure.mapNotNull { it.diastolic }.avg(),
            pulse = pressure.mapNotNull { it.pulse }.avg(),
            weightGrams = rows.mapNotNull { it.weightGrams }.takeIf { it.isNotEmpty() }
                ?.let { (it.average() / 100.0).roundToInt() * 100 },
        )
    }
}
