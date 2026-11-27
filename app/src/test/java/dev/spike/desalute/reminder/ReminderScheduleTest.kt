package dev.spike.desalute.reminder

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderScheduleTest {
    private val rome = ZoneId.of("Europe/Rome")

    private fun at(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), rome)

    private fun next(now: String, day: DayOfWeek, time: String) =
        ReminderSchedule.nextFire(at(now), day, LocalTime.parse(time)).toLocalDateTime().toString()

    @Test
    fun laterTodayIfDayMatchesAndTimeAhead() {
        // 2026-11-23 is a Monday.
        assertEquals("2026-11-23T08:00", next("2026-11-23T07:59", DayOfWeek.MONDAY, "08:00"))
    }

    @Test
    fun nextWeekIfTimeAlreadyPassedToday() {
        assertEquals("2026-11-30T08:00", next("2026-11-23T08:00", DayOfWeek.MONDAY, "08:00"))
        assertEquals("2026-11-30T08:00", next("2026-11-23T09:00", DayOfWeek.MONDAY, "08:00"))
    }

    @Test
    fun laterThisWeek() {
        assertEquals("2026-11-29T20:30", next("2026-11-27T10:00", DayOfWeek.SUNDAY, "20:30"))
    }

    @Test
    fun acrossNewYear() {
        assertEquals("2027-01-04T08:00", next("2026-12-29T12:00", DayOfWeek.MONDAY, "08:00"))
    }

    @Test
    fun springForwardGapMovesLater() {
        // Clocks jump 02:00 -> 03:00 on Sunday 2027-03-28 in Rome.
        assertEquals("2027-03-28T03:30", next("2027-03-27T12:00", DayOfWeek.SUNDAY, "02:30"))
    }

    @Test
    fun keepsLocalTimeAcrossDaylightSavingChange() {
        // Week spanning the 2026-10-25 change back to standard time: still 08:00 local.
        val fire = ReminderSchedule.nextFire(at("2026-10-20T09:00"), DayOfWeek.MONDAY, LocalTime.of(8, 0))
        assertEquals("2026-10-26T08:00", fire.toLocalDateTime().toString())
        assertEquals(1, fire.offset.totalSeconds / 3600)
    }
}
