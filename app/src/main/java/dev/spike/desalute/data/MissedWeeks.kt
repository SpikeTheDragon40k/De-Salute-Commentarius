package dev.spike.desalute.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/** An ISO week (Monday to Sunday). */
data class IsoWeek(val monday: LocalDate) {
    init {
        require(monday.dayOfWeek == DayOfWeek.MONDAY) { "Not a Monday: $monday" }
    }

    val weekBasedYear: Int get() = monday.get(IsoFields.WEEK_BASED_YEAR)
    val number: Int get() = monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    val sunday: LocalDate get() = monday.plusDays(6)

    fun contains(date: LocalDate) = !date.isBefore(monday) && !date.isAfter(sunday)

    companion object {
        fun of(date: LocalDate) = IsoWeek(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    }
}

object MissedWeeks {
    /**
     * Weeks without a covered day (see [Completeness.coveredDates]), from the week of the
     * very first entry of any kind up to the last completed week (the current week is never
     * "missed" yet). Newest first. Computed, never stored.
     *
     * @param coveredDates days that have every required measurement
     * @param since date of the first entry of any kind; null when there are none
     */
    fun compute(coveredDates: Collection<LocalDate>, today: LocalDate, since: LocalDate? = coveredDates.minOrNull()): List<IsoWeek> {
        val first = since ?: return emptyList()
        val covered = coveredDates.map { IsoWeek.of(it).monday }.toSet()
        val lastCompleted = IsoWeek.of(today).monday.minusWeeks(1)
        val missed = mutableListOf<IsoWeek>()
        var monday = lastCompleted
        val start = IsoWeek.of(first).monday
        while (!monday.isBefore(start)) {
            if (monday !in covered) missed += IsoWeek(monday)
            monday = monday.minusWeeks(1)
        }
        return missed
    }
}
