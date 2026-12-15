package dev.spike.desalute.export

import dev.spike.desalute.data.DoseLog
import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.MedicationWithTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Stored by name in the CSV (lowercase): never rename a constant. */
enum class DoseRowStatus { TAKEN, SKIPPED, NOT_RECORDED }

/** One line of the dose history: a scheduled dose (recorded or not) or a dose taken as needed. */
data class DoseRow(
    val medicationId: Long,
    val medication: String,
    /** Null for a dose taken as needed. */
    val scheduledAt: ZonedDateTime?,
    /** Null when nothing was recorded. */
    val recordedAt: ZonedDateTime?,
    val status: DoseRowStatus,
    val units: Int,
)

/** Counts per medication over the report's range. */
data class MedicationSummary(
    val name: String,
    val taken: Int,
    val skipped: Int,
    val notRecorded: Int,
    val asNeeded: Int,
)

data class DoseReportModel(val rows: List<DoseRow>, val summaries: List<MedicationSummary>)

/**
 * Dose history for the export. Slots come from the current schedule (they are never stored), so
 * "not recorded" is counted from it; every recorded dose is listed whatever the schedule is now.
 */
object DoseReport {
    fun build(
        meds: List<MedicationWithTimes>,
        logs: List<DoseLog>,
        range: DateRange,
        now: ZonedDateTime,
    ): DoseReportModel {
        val zone = now.zone
        val names = meds.associate { it.medication.id to it.medication.name }
        val firstDay = range.from ?: meds.minOfOrNull { Instant.ofEpochMilli(it.medication.createdAt).atZone(zone).toLocalDate() }
        val nowMs = now.toInstant().toEpochMilli()
        val slots = if (firstDay == null) {
            emptyList()
        } else {
            DoseSlots.between(meds, firstDay, minOf(range.to, now.toLocalDate()), zone).filter { it.at <= nowMs }
        }
        val logged = logs.filter { it.scheduledAt != null }.map { it.medicationId to it.scheduledAt!! }.toSet()

        fun Long.at(zoneId: String): ZonedDateTime =
            Instant.ofEpochMilli(this).atZone(runCatching { ZoneId.of(zoneId) }.getOrDefault(zone))

        val notRecorded = slots.filter { (it.medicationId to it.at) !in logged }.map {
            DoseRow(
                medicationId = it.medicationId,
                medication = names[it.medicationId].orEmpty(),
                scheduledAt = Instant.ofEpochMilli(it.at).atZone(zone),
                recordedAt = null,
                status = DoseRowStatus.NOT_RECORDED,
                units = it.units,
            )
        }
        val recorded = logs.filter { it.medicationId in names }.mapNotNull { log ->
            val scheduled = log.scheduledAt?.at(log.zoneId)
            val day: LocalDate = (scheduled ?: log.at.at(log.zoneId)).toLocalDate()
            if (!range.contains(day)) return@mapNotNull null
            DoseRow(
                medicationId = log.medicationId,
                medication = names.getValue(log.medicationId),
                scheduledAt = scheduled,
                recordedAt = log.at.at(log.zoneId),
                status = if (log.status == DoseStatus.TAKEN) DoseRowStatus.TAKEN else DoseRowStatus.SKIPPED,
                units = log.units,
            )
        }
        val rows = (notRecorded + recorded).sortedWith(
            compareBy<DoseRow> { (it.scheduledAt ?: it.recordedAt)!!.toInstant() }.thenBy { it.medication.lowercase() },
        )
        val summaries = meds.map { m ->
            val mine = rows.filter { it.medicationId == m.medication.id }
            MedicationSummary(
                name = m.medication.name,
                taken = mine.count { it.status == DoseRowStatus.TAKEN && it.scheduledAt != null },
                skipped = mine.count { it.status == DoseRowStatus.SKIPPED },
                notRecorded = mine.count { it.status == DoseRowStatus.NOT_RECORDED },
                asNeeded = mine.count { it.status == DoseRowStatus.TAKEN && it.scheduledAt == null },
            )
        }.filter { it.taken + it.skipped + it.notRecorded + it.asNeeded > 0 }
        return DoseReportModel(rows, summaries)
    }
}
