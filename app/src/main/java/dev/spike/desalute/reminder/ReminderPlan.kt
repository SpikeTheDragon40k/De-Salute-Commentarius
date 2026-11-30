package dev.spike.desalute.reminder

import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.ReminderFrequency
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/** Which days and times the reminder fires, from the settings. Plain Kotlin, unit-tested. */
object ReminderPlan {
    /** One (day, time) per day the reminder fires, Monday first. */
    fun slots(s: AppSettings): List<Pair<DayOfWeek, LocalTime>> {
        val days = when (s.reminderFrequency) {
            ReminderFrequency.WEEKLY -> return listOf(s.reminderDay to s.reminderTime)
            ReminderFrequency.CHOSEN_DAYS -> s.reminderDays.ifEmpty { setOf(s.reminderDay) }
            ReminderFrequency.DAILY -> DayOfWeek.entries.toSet()
        }
        return days.sorted().map { it to timeFor(s, it) }
    }

    fun timeFor(s: AppSettings, day: DayOfWeek): LocalTime =
        if (s.reminderFrequency == ReminderFrequency.WEEKLY || s.sameTimeEveryDay) s.reminderTime
        else s.dayTimes[day] ?: s.reminderTime

    /** The earliest upcoming reminder strictly after [now]. */
    fun nextFire(now: ZonedDateTime, s: AppSettings): ZonedDateTime =
        slots(s).minOf { (day, time) -> ReminderSchedule.nextFire(now, day, time) }

    /** Weekly keeps the "weekly entry" wording; more frequent reminders say "a measurement". */
    fun isWeekly(s: AppSettings) = s.reminderFrequency == ReminderFrequency.WEEKLY
}
