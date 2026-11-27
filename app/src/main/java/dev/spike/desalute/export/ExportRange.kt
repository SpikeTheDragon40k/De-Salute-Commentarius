package dev.spike.desalute.export

import java.time.LocalDate

enum class RangePreset { LAST_3_MONTHS, LAST_YEAR, ALL, CUSTOM }

/** Inclusive date range; [from] null means "from the first entry". */
data class DateRange(val from: LocalDate?, val to: LocalDate) {
    fun contains(date: LocalDate) = (from == null || !date.isBefore(from)) && !date.isAfter(to)

    companion object {
        fun of(preset: RangePreset, today: LocalDate, customFrom: LocalDate, customTo: LocalDate) = when (preset) {
            RangePreset.LAST_3_MONTHS -> DateRange(today.minusMonths(3).plusDays(1), today)
            RangePreset.LAST_YEAR -> DateRange(today.minusYears(1).plusDays(1), today)
            RangePreset.ALL -> DateRange(null, today)
            RangePreset.CUSTOM -> if (customFrom.isAfter(customTo)) {
                DateRange(customTo, customFrom)
            } else {
                DateRange(customFrom, customTo)
            }
        }
    }
}
