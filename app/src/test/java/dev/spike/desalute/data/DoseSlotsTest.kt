package dev.spike.desalute.data

import dev.spike.desalute.data.DoseSlots.bit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoseSlotsTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val monday = LocalDate.of(2026, 12, 14)
    private val created = monday.minusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun med(id: Long, stock: Int, vararg times: MedicationTime, reorder: Int = 7, createdAt: Long = created) =
        MedicationWithTimes(Medication(id, "M$id", 20, stock, reorder, createdAt, createdAt), times.toList())

    private fun time(h: Int, m: Int = 0, mask: Int = DoseSlots.EVERY_DAY, units: Int = 1) =
        MedicationTime(minuteOfDay = h * 60 + m, daysMask = mask, units = units)

    private fun at(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun slotsAreInTimeOrderAcrossMedications() {
        val a = med(1, 20, time(20), time(8))
        val b = med(2, 20, time(8, units = 2))
        val slots = DoseSlots.between(listOf(a, b), monday, monday, zone)
        assertEquals(listOf(at(monday, 8), at(monday, 8), at(monday, 20)), slots.map { it.at })
        // Two medications at the same time are two separate slots.
        assertEquals(listOf(1L, 2L, 1L), slots.map { it.medicationId })
        assertEquals(listOf(1, 2, 1), slots.map { it.units })
    }

    @Test
    fun chosenDaysOnly() {
        val mask = DayOfWeek.MONDAY.bit() or DayOfWeek.WEDNESDAY.bit()
        val slots = DoseSlots.between(listOf(med(1, 20, time(9, mask = mask))), monday, monday.plusDays(6), zone)
        assertEquals(listOf(at(monday, 9), at(monday.plusDays(2), 9)), slots.map { it.at })
    }

    @Test
    fun noSlotsBeforeTheMedicationWasAdded() {
        val addedTuesday = at(monday.plusDays(1), 15)
        val slots = DoseSlots.between(listOf(med(1, 20, time(8), createdAt = addedTuesday)), monday, monday.plusDays(2), zone)
        // Tuesday counts from its own start; Monday doesn't.
        assertEquals(listOf(at(monday.plusDays(1), 8), at(monday.plusDays(2), 8)), slots.map { it.at })
    }

    @Test
    fun daylightSavingDayKeepsTheLocalTime() {
        val springForward = LocalDate.of(2027, 3, 28)
        val slots = DoseSlots.between(listOf(med(1, 20, time(8))), springForward, springForward, zone)
        assertEquals(springForward.atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), slots.single().at)
    }

    @Test
    fun logsAnswerTheirOwnSlotOnly() {
        val slots = DoseSlots.between(listOf(med(1, 20, time(8)), med(2, 20, time(8))), monday, monday, zone)
        val log = DoseLog(1, 1, at(monday, 8), at(monday, 8, 5), "Europe/Rome", DoseStatus.TAKEN, 1)
        val states = DoseSlots.withLogs(slots, listOf(log, log.copy(id = 2, scheduledAt = null)))
        assertEquals(log, states[0].log)
        assertNull(states[1].log)
    }

    @Test
    fun daysLeftUsesTheAverageDailyDose() {
        // 1 a day + 2 on Mon/Wed/Fri = 13 units a week.
        val mwf = DayOfWeek.MONDAY.bit() or DayOfWeek.WEDNESDAY.bit() or DayOfWeek.FRIDAY.bit()
        val m = med(1, 26, time(8), time(20, mask = mwf, units = 2))
        assertEquals(13.0 / 7, DoseSlots.unitsPerDay(m.times), 1e-9)
        assertEquals(14, DoseSlots.daysLeft(m))
        assertNull(DoseSlots.daysLeft(med(1, 26))) // as needed only
    }

    @Test
    fun reorderWarningAtOrBelowTheChosenDays() {
        assertTrue(DoseSlots.needsReorder(med(1, 7, time(8))))
        assertFalse(DoseSlots.needsReorder(med(1, 8, time(8))))
        assertFalse(DoseSlots.needsReorder(med(1, 0, time(8), reorder = 0))) // warning off
        assertFalse(DoseSlots.needsReorder(med(1, 0))) // no schedule, no estimate
    }
}
