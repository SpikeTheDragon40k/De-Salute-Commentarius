package dev.spike.desalute.reminder

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

object ReminderSchedule {
    /**
     * The next [day] at [time] strictly after [now], in [now]'s time zone. A time that falls in a
     * daylight-saving gap moves forward by the length of the gap (02:30 becomes 03:30).
     */
    fun nextFire(now: ZonedDateTime, day: DayOfWeek, time: LocalTime): ZonedDateTime {
        val candidate = now.toLocalDate()
            .with(TemporalAdjusters.nextOrSame(day))
            .atTime(time)
            .atZone(now.zone)
        return if (candidate.isAfter(now)) {
            candidate
        } else {
            now.toLocalDate().with(TemporalAdjusters.next(day)).atTime(time).atZone(now.zone)
        }
    }
}
