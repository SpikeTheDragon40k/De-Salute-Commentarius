package dev.spike.desalute.data

import java.time.Instant

enum class EntryField { DATE, GLUCOSE, SYSTOLIC, DIASTOLIC, PULSE, NOTE, MEASUREMENTS }

sealed interface FieldError {
    data object Required : FieldError

    data object NotANumber : FieldError

    data class OutOfRange(val min: Int, val max: Int) : FieldError

    data object DiastolicNotBelowSystolic : FieldError

    data class TooLong(val max: Int) : FieldError

    data object InFuture : FieldError

    /** Neither glucose nor blood pressure was entered. */
    data object NothingMeasured : FieldError
}

/** What the user typed, as text. Empty means "not measured". */
data class EntryInput(
    val measuredAt: Instant,
    val glucose: String,
    val glucoseContext: GlucoseContext = GlucoseContext.FASTING,
    val systolic: String,
    val diastolic: String,
    val pulse: String,
    val note: String,
)

/** Blood pressure and pulse, always measured together. */
data class BloodPressure(val systolic: Int, val diastolic: Int, val pulse: Int)

/** A checked entry, ready to save: glucose, blood pressure, or both. */
data class ValidEntry(
    val measuredAt: Instant,
    val glucoseMgDl: Int?,
    val glucoseContext: GlucoseContext,
    val bloodPressure: BloodPressure?,
    val note: String?,
)

sealed interface ValidationResult {
    data class Valid(val entry: ValidEntry) : ValidationResult

    data class Invalid(val errors: Map<EntryField, FieldError>) : ValidationResult
}

/**
 * Plausibility checks that catch typos. These are not medical targets: a value inside the range
 * can still be worrying, and the app never says so.
 */
object EntryValidator {
    val GLUCOSE = 20..600
    val SYSTOLIC = 60..260
    val DIASTOLIC = 30..160
    val PULSE = 30..220
    const val NOTE_MAX = 500

    fun validate(input: EntryInput, now: Instant): ValidationResult {
        val errors = mutableMapOf<EntryField, FieldError>()

        fun number(field: EntryField, text: String, range: IntRange): Int? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) {
                errors[field] = FieldError.Required
                return null
            }
            val value = trimmed.takeIf { t -> t.all { it in '0'..'9' } }?.toIntOrNull()
            if (value == null) {
                errors[field] = FieldError.NotANumber
                return null
            }
            if (value !in range) {
                errors[field] = FieldError.OutOfRange(range.first, range.last)
                return null
            }
            return value
        }

        if (input.measuredAt.isAfter(now)) errors[EntryField.DATE] = FieldError.InFuture

        val hasGlucose = input.glucose.isNotBlank()
        val glucose = if (hasGlucose) number(EntryField.GLUCOSE, input.glucose, GLUCOSE) else null

        // Blood pressure and pulse: all three or none.
        val hasPressure = listOf(input.systolic, input.diastolic, input.pulse).any { it.isNotBlank() }
        var pressure: BloodPressure? = null
        if (hasPressure) {
            val systolic = number(EntryField.SYSTOLIC, input.systolic, SYSTOLIC)
            val diastolic = number(EntryField.DIASTOLIC, input.diastolic, DIASTOLIC)
            val pulse = number(EntryField.PULSE, input.pulse, PULSE)
            if (systolic != null && diastolic != null && diastolic >= systolic) {
                errors[EntryField.DIASTOLIC] = FieldError.DiastolicNotBelowSystolic
            }
            if (systolic != null && diastolic != null && pulse != null) pressure = BloodPressure(systolic, diastolic, pulse)
        }
        if (!hasGlucose && !hasPressure) errors[EntryField.MEASUREMENTS] = FieldError.NothingMeasured

        val note = input.note.trim()
        if (note.length > NOTE_MAX) errors[EntryField.NOTE] = FieldError.TooLong(NOTE_MAX)

        if (errors.isNotEmpty()) return ValidationResult.Invalid(errors)
        return ValidationResult.Valid(
            ValidEntry(
                measuredAt = input.measuredAt,
                glucoseMgDl = glucose,
                glucoseContext = input.glucoseContext,
                bloodPressure = pressure,
                note = note.ifEmpty { null },
            ),
        )
    }
}
