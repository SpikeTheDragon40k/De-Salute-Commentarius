package dev.spike.desalute.data

import java.time.Instant

enum class EntryField { DATE, GLUCOSE, SYSTOLIC, DIASTOLIC, PULSE, NOTE }

sealed interface FieldError {
    data object Required : FieldError

    data object NotANumber : FieldError

    data class OutOfRange(val min: Int, val max: Int) : FieldError

    data object DiastolicNotBelowSystolic : FieldError

    data class TooLong(val max: Int) : FieldError

    data object InFuture : FieldError
}

/** What the user typed, as text. */
data class EntryInput(
    val measuredAt: Instant,
    val glucose: String,
    val systolic: String,
    val diastolic: String,
    val pulse: String,
    val note: String,
)

/** A checked entry, ready to save. */
data class ValidEntry(
    val measuredAt: Instant,
    val glucoseMgDl: Int,
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int,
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
        val glucose = number(EntryField.GLUCOSE, input.glucose, GLUCOSE)
        val systolic = number(EntryField.SYSTOLIC, input.systolic, SYSTOLIC)
        val diastolic = number(EntryField.DIASTOLIC, input.diastolic, DIASTOLIC)
        val pulse = number(EntryField.PULSE, input.pulse, PULSE)
        if (systolic != null && diastolic != null && diastolic >= systolic) {
            errors[EntryField.DIASTOLIC] = FieldError.DiastolicNotBelowSystolic
        }
        val note = input.note.trim()
        if (note.length > NOTE_MAX) errors[EntryField.NOTE] = FieldError.TooLong(NOTE_MAX)

        if (errors.isNotEmpty()) return ValidationResult.Invalid(errors)
        return ValidationResult.Valid(
            ValidEntry(
                measuredAt = input.measuredAt,
                glucoseMgDl = glucose!!,
                systolic = systolic!!,
                diastolic = diastolic!!,
                pulse = pulse!!,
                note = note.ifEmpty { null },
            ),
        )
    }
}
