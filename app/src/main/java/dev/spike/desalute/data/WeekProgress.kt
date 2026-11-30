package dev.spike.desalute.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How the current ISO week stands for the weekly habit. */
data class WeekProgress(val week: IsoWeek, val state: State) {
    enum class State {
        /** A complete entry (fasting glucose + blood pressure + weight) exists this week. */
        DONE,

        /** Something was measured this week, but no single entry is complete. */
        PARTIAL,

        /** Nothing yet this week. */
        NOT_STARTED,
    }

    companion object {
        fun of(entries: List<EntryWithReadings>, today: LocalDate): WeekProgress {
            val week = IsoWeek.of(today)
            val thisWeek = entries.filter { week.contains(it.localDate()) }
            val state = when {
                thisWeek.any { it.isComplete } -> State.DONE
                thisWeek.isNotEmpty() -> State.PARTIAL
                else -> State.NOT_STARTED
            }
            return WeekProgress(week, state)
        }
    }
}

/** The entry's date in its own time zone, as the diary shows it. */
fun EntryWithReadings.localDate(): LocalDate {
    val zone = runCatching { ZoneId.of(entry.zoneId) }.getOrDefault(ZoneId.systemDefault())
    return Instant.ofEpochMilli(entry.measuredAt).atZone(zone).toLocalDate()
}

/** The most recent values, shown as hints in a new entry's form to catch typos. */
data class LastValues(
    val glucose: GlucoseReading?,
    val bloodPressure: BloodPressure?,
    val weightGrams: Int? = null,
) {
    companion object {
        fun of(entries: List<EntryWithReadings>): LastValues {
            val newestFirst = entries.sortedByDescending { it.entry.measuredAt }
            val glucose = newestFirst.firstNotNullOfOrNull { it.glucose }
            val pressure = newestFirst.firstOrNull { it.hasBloodPressure }?.entry?.let { e ->
                BloodPressure(e.systolic!!, e.diastolic!!, e.pulse!!)
            }
            val weight = newestFirst.firstNotNullOfOrNull { it.entry.weightGrams }
            return LastValues(glucose, pressure, weight)
        }
    }
}
