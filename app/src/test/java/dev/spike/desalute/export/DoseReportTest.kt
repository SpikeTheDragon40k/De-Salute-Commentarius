package dev.spike.desalute.export

import dev.spike.desalute.data.DoseLog
import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.Medication
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationWithTimes
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DoseReportTest {
    private val zone = ZoneId.of("Europe/Rome")

    private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(zone)

    private fun ms(text: String) = at(text).toInstant().toEpochMilli()

    private fun med(id: Long, name: String, hour: Int) = MedicationWithTimes(
        Medication(id = id, name = name, unitsPerBox = 20, stock = 20, reorderDays = 0, createdAt = ms("2026-12-01T07:00"), updatedAt = 0),
        listOf(MedicationTime(medicationId = id, minuteOfDay = hour * 60, daysMask = DoseSlots.EVERY_DAY, units = 1)),
    )

    private fun log(id: Long, slot: String?, at: String, status: DoseStatus = DoseStatus.TAKEN) =
        DoseLog(medicationId = id, scheduledAt = slot?.let(::ms), at = ms(at), zoneId = zone.id, status = status, units = if (status == DoseStatus.TAKEN) 1 else 0)

    private val range = DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-03"))

    @Test
    fun countsTakenSkippedNotRecordedAndAsNeeded() {
        val logs = listOf(
            log(1, "2026-12-01T08:00", "2026-12-01T08:05"),
            log(1, "2026-12-02T08:00", "2026-12-02T09:00", DoseStatus.SKIPPED),
            log(1, null, "2026-12-02T15:00"),
        )
        val report = DoseReport.build(listOf(med(1, "A", 8)), logs, range, at("2026-12-03T12:00"))
        assertEquals(listOf(MedicationSummary("A", taken = 1, skipped = 1, notRecorded = 1, asNeeded = 1)), report.summaries)
        assertEquals(
            listOf(DoseRowStatus.TAKEN, DoseRowStatus.SKIPPED, DoseRowStatus.TAKEN, DoseRowStatus.NOT_RECORDED),
            report.rows.map { it.status },
        )
    }

    @Test
    fun futureSlotsAreNotCountedAsNotRecorded() {
        val report = DoseReport.build(listOf(med(1, "A", 20)), emptyList(), range, at("2026-12-03T12:00"))
        // 1 and 2 December at 20:00; 3 December at 20:00 has not come yet.
        assertEquals(2, report.summaries.single().notRecorded)
    }

    @Test
    fun dosesOutsideTheRangeAreLeftOut() {
        val logs = listOf(log(1, "2026-11-30T08:00", "2026-11-30T08:00"), log(1, null, "2026-12-04T10:00"))
        val report = DoseReport.build(listOf(med(1, "A", 8)), logs, range, at("2026-12-05T12:00"))
        assertEquals(0, report.rows.count { it.status == DoseRowStatus.TAKEN })
    }

    @Test
    fun sameNameMedicationsStaySeparate() {
        val report = DoseReport.build(listOf(med(1, "A", 8), med(2, "A", 9)), emptyList(), range, at("2026-12-01T12:00"))
        assertEquals(listOf(1, 1), report.summaries.map { it.notRecorded })
    }

    @Test
    fun noMedicationsMeansAnEmptyReport() {
        val report = DoseReport.build(emptyList(), emptyList(), DateRange(null, LocalDate.parse("2026-12-03")), at("2026-12-03T12:00"))
        assertEquals(DoseReportModel(emptyList(), emptyList()), report)
    }

    @Test
    fun doseCsvListsEveryDoseAndGuardsNames() {
        val meds = listOf(med(1, "=cmd", 8))
        val logs = listOf(log(1, "2026-12-01T08:00", "2026-12-01T08:05"), log(1, null, "2026-12-01T15:00"))
        val rows = DoseReport.build(meds, logs, DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-01")), at("2026-12-01T16:00")).rows
        val lines = CsvWriter.writeDoses(rows, ',').removePrefix("﻿").split("\r\n")
        assertEquals("scheduled_at,recorded_at,medication,status,units", lines[0])
        assertEquals("2026-12-01T08:00:00+01:00,2026-12-01T08:05:00+01:00,'=cmd,taken,1", lines[1])
        assertEquals(",2026-12-01T15:00:00+01:00,'=cmd,taken,1", lines[2])
    }
}
