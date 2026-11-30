package dev.spike.desalute.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryField
import dev.spike.desalute.data.EntryInput
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.EntryValidator
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.FieldError
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import dev.spike.desalute.data.LastValues
import dev.spike.desalute.data.Weight
import java.util.Locale
import dev.spike.desalute.data.ValidationResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EntryFormState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val dateTime: LocalDateTime = LocalDateTime.MIN,
    val zone: ZoneId = ZoneId.systemDefault(),
    val glucose: String = "",
    val glucoseContext: GlucoseContext = GlucoseContext.FASTING,
    val systolic: String = "",
    val diastolic: String = "",
    val pulse: String = "",
    /** kg as typed, with comma or point. */
    val weight: String = "",
    val note: String = "",
    /** Shown only after the first save attempt, then kept up to date while typing. */
    val errors: Map<EntryField, FieldError> = emptyMap(),
    val saving: Boolean = false,
    /** True once saved or deleted: the screen should close. */
    val finished: Boolean = false,
    /** Previous values shown under empty fields of a new entry; null when editing. */
    val hints: LastValues? = null,
)

class EntryViewModel(
    private val repository: EntryRepository,
    private val entryId: Long?,
    private val clock: () -> Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(EntryFormState())
    val state: StateFlow<EntryFormState> = _state.asStateFlow()
    private var existing: EntryWithReadings? = null
    private var showErrors = false

    init {
        viewModelScope.launch {
            val c = clock()
            val loaded = entryId?.let { repository.get(it) }
            existing = loaded
            _state.value = if (loaded == null) {
                EntryFormState(
                    loading = false,
                    isNew = true,
                    dateTime = LocalDateTime.now(c).truncatedTo(ChronoUnit.MINUTES),
                    zone = c.zone,
                    hints = LastValues.of(repository.getAll()),
                )
            } else {
                val e = loaded.entry
                val zone = runCatching { ZoneId.of(e.zoneId) }.getOrDefault(c.zone)
                EntryFormState(
                    loading = false,
                    isNew = false,
                    dateTime = Instant.ofEpochMilli(e.measuredAt).atZone(zone).toLocalDateTime(),
                    zone = zone,
                    glucose = loaded.glucose?.valueMgDl?.toString().orEmpty(),
                    glucoseContext = loaded.glucose?.context ?: GlucoseContext.FASTING,
                    systolic = e.systolic?.toString().orEmpty(),
                    diastolic = e.diastolic?.toString().orEmpty(),
                    pulse = e.pulse?.toString().orEmpty(),
                    weight = e.weightGrams?.let { Weight.format(it, Locale.getDefault()) }.orEmpty(),
                    note = e.note.orEmpty(),
                )
            }
        }
    }

    private fun digits(s: String) = s.filter { it in '0'..'9' }.take(3)

    fun onGlucose(s: String) = edit { copy(glucose = digits(s)) }
    fun onGlucoseContext(c: GlucoseContext) = edit { copy(glucoseContext = c) }
    fun onSystolic(s: String) = edit { copy(systolic = digits(s)) }
    fun onDiastolic(s: String) = edit { copy(diastolic = digits(s)) }
    fun onPulse(s: String) = edit { copy(pulse = digits(s)) }
    fun onWeight(s: String) = edit { copy(weight = s.filter { it in '0'..'9' || it == ',' || it == '.' }.take(5)) }
    fun onNote(s: String) = edit { copy(note = s.take(EntryValidator.NOTE_MAX)) }
    fun onDate(date: LocalDate) = edit { copy(dateTime = LocalDateTime.of(date, dateTime.toLocalTime())) }
    fun onTime(time: LocalTime) = edit { copy(dateTime = LocalDateTime.of(dateTime.toLocalDate(), time)) }

    private inline fun edit(change: EntryFormState.() -> EntryFormState) {
        _state.update { s ->
            val next = s.change()
            if (showErrors) next.copy(errors = validate(next).errorsOrEmpty()) else next
        }
    }

    private fun input(s: EntryFormState) = EntryInput(
        measuredAt = s.dateTime.atZone(s.zone).toInstant(),
        glucose = s.glucose,
        glucoseContext = s.glucoseContext,
        systolic = s.systolic,
        diastolic = s.diastolic,
        pulse = s.pulse,
        weight = s.weight,
        note = s.note,
    )

    private fun validate(s: EntryFormState) = EntryValidator.validate(input(s), clock().instant())

    private fun ValidationResult.errorsOrEmpty() =
        (this as? ValidationResult.Invalid)?.errors.orEmpty()

    fun save() {
        val s = _state.value
        if (s.loading || s.saving) return
        showErrors = true
        when (val result = validate(s)) {
            is ValidationResult.Invalid -> _state.value = s.copy(errors = result.errors)
            is ValidationResult.Valid -> {
                _state.value = s.copy(errors = emptyMap(), saving = true)
                val v = result.entry
                viewModelScope.launch {
                    val reading = v.glucoseMgDl?.let { GlucoseReading(context = v.glucoseContext, valueMgDl = it) }
                    val bp = v.bloodPressure
                    val old = existing
                    if (old == null) {
                        repository.add(
                            Entry(
                                measuredAt = v.measuredAt.toEpochMilli(),
                                zoneId = s.zone.id,
                                systolic = bp?.systolic,
                                diastolic = bp?.diastolic,
                                pulse = bp?.pulse,
                                note = v.note,
                                weightGrams = v.weightGrams,
                                createdAt = 0,
                                updatedAt = 0,
                            ),
                            listOfNotNull(reading),
                        )
                    } else {
                        // The form edits one reading; any others a later version may add are kept.
                        val shown = old.glucose
                        val others = old.readings.filter { it !== shown }
                        repository.update(
                            old.entry.copy(
                                measuredAt = v.measuredAt.toEpochMilli(),
                                systolic = bp?.systolic,
                                diastolic = bp?.diastolic,
                                pulse = bp?.pulse,
                                note = v.note,
                                weightGrams = v.weightGrams,
                            ),
                            others + listOfNotNull(reading),
                        )
                    }
                    _state.update { it.copy(saving = false, finished = true) }
                }
            }
        }
    }

    fun delete() {
        val id = existing?.entry?.id ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            repository.delete(id)
            _state.update { it.copy(saving = false, finished = true) }
        }
    }

    companion object {
        fun factory(repository: EntryRepository, entryId: Long?, clock: () -> Clock): ViewModelProvider.Factory =
            viewModelFactory { initializer { EntryViewModel(repository, entryId, clock) } }
    }
}
