package dev.spike.desalute.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One scheduled dose: [units] of a medication at [at] (epoch milliseconds). */
data class DoseSlot(
    val medicationId: Long,
    val at: Long,
    val units: Int,
)

/** A slot together with what the user recorded for it, if anything. */
data class SlotState(val slot: DoseSlot, val log: DoseLog?)

object DoseSlots {
    const val EVERY_DAY = 0b111_1111

    fun DayOfWeek.bit(): Int = 1 shl ordinal

    fun MedicationTime.isOn(day: DayOfWeek) = daysMask and day.bit() != 0

    fun MedicationTime.localTime(): LocalTime = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)

    /**
     * Every scheduled dose from [from] to [to] (both inclusive) in [zone], oldest first; slots at
     * the same time keep the medications' order. A medication starts on the day it was created,
     * so adding one today doesn't show weeks of doses it never had.
     */
    fun between(meds: List<MedicationWithTimes>, from: LocalDate, to: LocalDate, zone: ZoneId): List<DoseSlot> {
        val out = ArrayList<DoseSlot>()
        var day = from
        while (!day.isAfter(to)) {
            for (m in meds) {
                val start = java.time.Instant.ofEpochMilli(m.medication.createdAt).atZone(zone).toLocalDate()
                if (day.isBefore(start)) continue
                for (t in m.times) {
                    if (!t.isOn(day.dayOfWeek)) continue
                    val at = day.atTime(t.localTime()).atZone(zone).toInstant().toEpochMilli()
                    out += DoseSlot(m.medication.id, at, t.units)
                }
            }
            day = day.plusDays(1)
        }
        return out.sortedBy { it.at }
    }

    /** Pairs each slot with the log that answers it (same medication and scheduled time). */
    fun withLogs(slots: List<DoseSlot>, logs: List<DoseLog>): List<SlotState> {
        val byKey = logs.filter { it.scheduledAt != null }.associateBy { it.medicationId to it.scheduledAt!! }
        return slots.map { SlotState(it, byKey[it.medicationId to it.at]) }
    }

    /** Average units a day over a week; 0 for a medication taken only as needed. */
    fun unitsPerDay(times: List<MedicationTime>): Double =
        times.sumOf { t -> t.units * Integer.bitCount(t.daysMask and EVERY_DAY) } / 7.0

    /** Whole days the stock lasts at the scheduled rate, or null with no schedule. */
    fun daysLeft(m: MedicationWithTimes): Int? {
        val perDay = unitsPerDay(m.times)
        if (perDay <= 0.0) return null
        return (m.medication.stock / perDay).toInt()
    }

    /** True when the stock lasts [Medication.reorderDays] days or fewer (and the warning is on). */
    fun needsReorder(m: MedicationWithTimes): Boolean {
        val left = daysLeft(m) ?: return false
        return m.medication.reorderDays > 0 && left <= m.medication.reorderDays
    }
}
