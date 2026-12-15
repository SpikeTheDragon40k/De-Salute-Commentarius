package dev.spike.desalute.reminder

import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.Medication
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationWithTimes
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class DosePlanTest {
    private val zone = ZoneId.of("Europe/Rome")

    private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(zone)

    /** Created on Monday 2026-12-07 at 09:00. */
    private val created = at("2026-12-07T09:00").toInstant().toEpochMilli()

    private fun dose(id: Long, hour: Int, minute: Int = 0, mask: Int = DoseSlots.EVERY_DAY, name: String? = null) =
        PlannedDose(id, name, hour * 60 + minute, mask, created)

    @Test
    fun nextFireIsTheEarliestUpcomingTime() {
        val plan = DosePlan(listOf(dose(1, 8), dose(2, 20)))
        assertEquals(at("2026-12-10T20:00"), plan.nextFire(at("2026-12-10T08:00")))
        assertEquals(at("2026-12-11T08:00"), plan.nextFire(at("2026-12-10T20:00")))
    }

    @Test
    fun nothingScheduledMeansNoAlarm() {
        assertNull(DosePlan().nextFire(at("2026-12-10T08:00")))
    }

    @Test
    fun weeklyDoseOnAPastDayWaitsForNextWeek() {
        val monday = 1 shl DayOfWeek.MONDAY.ordinal
        val plan = DosePlan(listOf(dose(1, 8, mask = monday)))
        // Monday 14 December, after 08:00: the next one is the Monday after.
        assertEquals(at("2026-12-21T08:00"), plan.nextFire(at("2026-12-14T08:30")))
    }

    @Test
    fun noDoseBeforeTheMedicationsFirstDay() {
        val later = at("2026-12-12T15:00").toInstant().toEpochMilli()
        val plan = DosePlan(listOf(PlannedDose(1, null, 8 * 60, DoseSlots.EVERY_DAY, later)))
        assertEquals(at("2026-12-12T08:00"), plan.nextFire(at("2026-12-10T09:00")))
    }

    @Test
    fun severalMedicationsAtTheSameTimeAreDueTogether() {
        val plan = DosePlan(listOf(dose(1, 8, name = "A"), dose(2, 8, name = "B"), dose(3, 9, name = "C")))
        assertEquals(listOf("A", "B"), plan.dueAt(at("2026-12-10T08:00")).map { it.name })
        assertEquals(emptyList<PlannedDose>(), plan.dueAt(at("2026-12-10T08:01")))
    }

    @Test
    fun missedCountsSlotsSinceTheLastHandledTime() {
        val plan = DosePlan(
            listOf(dose(1, 8), dose(2, 20)),
            handledUpTo = at("2026-12-10T07:00").toInstant().toEpochMilli(),
        )
        // Phone off from 07:00 to the next day at 09:00: 08:00, 20:00 and 08:00 fell.
        assertEquals(3, plan.missed(at("2026-12-11T09:00")))
        assertEquals(0, plan.missed(at("2026-12-10T07:30")))
    }

    @Test
    fun missedLooksBackAWeekAtMost() {
        val plan = DosePlan(listOf(dose(1, 8)), handledUpTo = at("2026-12-07T09:00").toInstant().toEpochMilli())
        assertEquals(7, plan.missed(at("2026-12-31T09:00")))
    }

    @Test
    fun neverHandledMeansNothingMissed() {
        assertEquals(0, DosePlan(listOf(dose(1, 8))).missed(at("2026-12-20T09:00")))
    }

    @Test
    fun aTimeInTheSpringGapMovesForward() {
        // 29 March 2026, Rome: 02:00 to 03:00 does not exist.
        val plan = DosePlan(listOf(PlannedDose(1, null, 2 * 60 + 30, DoseSlots.EVERY_DAY, 0)))
        assertEquals(at("2026-03-29T03:30"), plan.nextFire(at("2026-03-29T01:00")))
    }

    @Test
    fun planFollowsTheMedicationsAndHidesNames() {
        val meds = listOf(
            MedicationWithTimes(
                Medication(id = 4, name = "Secret", unitsPerBox = 20, stock = 20, reorderDays = 7, createdAt = created, updatedAt = created),
                listOf(MedicationTime(medicationId = 4, minuteOfDay = 480, daysMask = DoseSlots.EVERY_DAY, units = 1)),
            ),
        )
        assertEquals(listOf<String?>(null), DosePlan.from(meds, withNames = false, handledUpTo = 1).doses.map { it.name })
        assertEquals(listOf<String?>("Secret"), DosePlan.from(meds, withNames = true, handledUpTo = 1).doses.map { it.name })
    }

    private fun stocked(stock: Int, reorderDays: Int, perDayTimes: Int = 1) = MedicationWithTimes(
        Medication(id = 1, name = "M", unitsPerBox = 20, stock = stock, reorderDays = reorderDays, createdAt = created, updatedAt = created),
        List(perDayTimes) { MedicationTime(medicationId = 1, minuteOfDay = 480 + it, daysMask = DoseSlots.EVERY_DAY, units = 1) },
    )

    @Test
    fun lowFromIsTheDayTheStockReachesTheThreshold() {
        val today = java.time.LocalDate.parse("2026-12-10")
        // 20 units, 1 a day, warn at 7 days: after 13 days 7 are left.
        assertEquals(today.plusDays(13), DosePlan.lowFrom(stocked(20, 7), today))
        // Already low: today.
        assertEquals(today, DosePlan.lowFrom(stocked(5, 7), today))
        // 2 a day, warn at 8 days: 20 units last 10 days; in 2 days 16 are left, 8 days.
        assertEquals(today.plusDays(2), DosePlan.lowFrom(stocked(20, 8, perDayTimes = 2), today))
        // Warning off.
        assertNull(DosePlan.lowFrom(stocked(5, 0), today))
    }

    @Test
    fun lowWarningIsShownOncePerEpisode() {
        val now = at("2026-12-10T09:00").toInstant().toEpochMilli()
        val low = DosePlan(lowStock = listOf(LowStock(1, null, from = now - 1)))
        assertEquals(1, low.lowDue(now).size)
        val shown = low.copy(lowStock = low.lowStock.map { it.copy(notified = true) })
        assertEquals(0, shown.lowDue(now).size)
        // Rewritten at the next unlock, still low: stays shown.
        assertEquals(0, low.keepNotified(shown, now).lowDue(now).size)
        // A box was added: the warning moves into the future and will be shown again then.
        val refilled = DosePlan(lowStock = listOf(LowStock(1, null, from = now + 86_400_000))).keepNotified(shown, now)
        assertEquals(1, refilled.lowDue(now + 86_400_000).size)
    }

    @Test
    fun version1PlansStillRead() {
        val v2 = DosePlan.encode(DosePlan(listOf(dose(1, 8)), handledUpTo = 5))
        val v1 = v2.copyOf(v2.size - 4).also { it[3] = 1 }
        assertEquals(DosePlan(listOf(dose(1, 8)), handledUpTo = 5), DosePlan.decode(v1))
    }

    @Test
    fun encodingRoundTrips() {
        val plan = DosePlan(
            listOf(dose(1, 8, name = "Àspirina ✓"), dose(2, 23, 59)),
            handledUpTo = 1234,
            lowStock = listOf(LowStock(1, "Àspirina ✓", 99, notified = true), LowStock(2, null, 100)),
        )
        assertEquals(plan, DosePlan.decode(DosePlan.encode(plan)))
        assertEquals(DosePlan(), DosePlan.decode(DosePlan.encode(DosePlan())))
    }

    @Test
    fun damagedOrUnknownBytesAreRejected() {
        val bytes = DosePlan.encode(DosePlan(listOf(dose(1, 8))))
        assertThrows(IOException::class.java) { DosePlan.decode(bytes.copyOf(bytes.size - 2)) }
        val future = bytes.copyOf().also { it[3] = 9 }
        assertThrows(IOException::class.java) { DosePlan.decode(future) }
    }
}
