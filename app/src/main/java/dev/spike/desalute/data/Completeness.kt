package dev.spike.desalute.data

import java.time.LocalDate

/** A measurement the user can mark as required each week. Stored by name: never rename. */
enum class RequiredMeasure { FASTING_GLUCOSE, BLOOD_PRESSURE, WEIGHT }

/**
 * When a week counts as complete: one day whose entries, together, have every required
 * measurement. With nothing required every measurement is optional and no week is ever missed.
 */
object Completeness {
    val ALL: Set<RequiredMeasure> = RequiredMeasure.entries.toSet()

    fun EntryWithReadings.provides(measure: RequiredMeasure): Boolean = when (measure) {
        RequiredMeasure.FASTING_GLUCOSE -> fastingGlucose != null
        RequiredMeasure.BLOOD_PRESSURE -> hasBloodPressure
        RequiredMeasure.WEIGHT -> hasWeight
    }

    /** Days (in each entry's own time zone) that cover their week; empty when nothing is required. */
    fun coveredDates(entries: List<EntryWithReadings>, required: Set<RequiredMeasure>): Set<LocalDate> {
        if (required.isEmpty()) return emptySet()
        return entries.groupBy { it.localDate() }
            .filterValues { day -> required.all { m -> day.any { it.provides(m) } } }
            .keys
    }

    /** Required measurements still missing on [date], in a stable order. */
    fun missingOn(entries: List<EntryWithReadings>, date: LocalDate, required: Set<RequiredMeasure>): List<RequiredMeasure> {
        val day = entries.filter { it.localDate() == date }
        return required.sorted().filter { m -> day.none { it.provides(m) } }
    }
}
