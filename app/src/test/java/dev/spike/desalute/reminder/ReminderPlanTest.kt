package dev.spike.desalute.reminder

import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.ReminderFrequency
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderPlanTest {
    private val rome = ZoneId.of("Europe/Rome")
    private fun at(s: String) = ZonedDateTime.of(LocalDateTime.parse(s), rome)
    private fun next(now: String, s: AppSettings) = ReminderPlan.nextFire(at(now), s).toLocalDateTime().toString()
    private fun t(s: String) = LocalTime.parse(s)

    @Test
    fun weeklyIsUnchanged() {
        val s = AppSettings(reminderDay = MONDAY, reminderTime = t("08:00"))
        // 2026-11-30 is a Monday.
        assertEquals("2026-11-30T08:00", next("2026-11-30T07:00", s))
        assertEquals("2026-12-07T08:00", next("2026-11-30T09:00", s))
    }

    @Test
    fun chosenDaysSameTime() {
        val s = AppSettings(
            reminderFrequency = ReminderFrequency.CHOSEN_DAYS,
            reminderDays = setOf(MONDAY, WEDNESDAY, FRIDAY),
            reminderTime = t("07:30"),
        )
        assertEquals("2026-12-02T07:30", next("2026-11-30T09:00", s)) // Monday after 07:30 -> Wednesday
        assertEquals("2026-12-04T07:30", next("2026-12-02T08:00", s)) // Wednesday -> Friday
        assertEquals("2026-12-07T07:30", next("2026-12-04T08:00", s)) // Friday -> next Monday
    }

    @Test
    fun chosenDaysWithTheirOwnTimes() {
        val s = AppSettings(
            reminderFrequency = ReminderFrequency.CHOSEN_DAYS,
            reminderDays = setOf(MONDAY, WEDNESDAY),
            sameTimeEveryDay = false,
            reminderTime = t("08:00"),
            dayTimes = mapOf(MONDAY to t("20:00")), // Wednesday falls back to 08:00
        )
        assertEquals("2026-11-30T20:00", next("2026-11-30T09:00", s))
        assertEquals("2026-12-02T08:00", next("2026-11-30T21:00", s))
    }

    @Test
    fun perDayTimesAreIgnoredWhenTheSwitchSaysSameTime() {
        val s = AppSettings(
            reminderFrequency = ReminderFrequency.DAILY,
            sameTimeEveryDay = true,
            reminderTime = t("08:00"),
            dayTimes = mapOf(MONDAY to t("20:00")),
        )
        assertEquals("2026-12-01T08:00", next("2026-11-30T09:00", s))
    }

    @Test
    fun dailyFiresEveryDayAcrossTheWeekend() {
        val s = AppSettings(reminderFrequency = ReminderFrequency.DAILY, reminderTime = t("21:00"))
        assertEquals("2026-12-05T21:00", next("2026-12-05T08:00", s)) // Saturday
        assertEquals("2026-12-06T21:00", next("2026-12-05T21:00", s)) // Sunday
        assertEquals(7, ReminderPlan.slots(s).size)
    }

    @Test
    fun emptyChosenDaysFallsBackToTheWeeklyDay() {
        val s = AppSettings(reminderFrequency = ReminderFrequency.CHOSEN_DAYS, reminderDays = emptySet(), reminderDay = FRIDAY)
        assertEquals(listOf(FRIDAY to t("08:00")), ReminderPlan.slots(s))
    }
}
