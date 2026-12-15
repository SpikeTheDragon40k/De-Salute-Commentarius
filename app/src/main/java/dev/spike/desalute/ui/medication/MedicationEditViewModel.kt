package dev.spike.desalute.ui.medication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.DoseSlots.bit
import dev.spike.desalute.data.Medication
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationValidator
import dev.spike.desalute.data.MedicationValidator.Field
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One scheduled time as edited on screen. */
data class TimeRow(
    val time: LocalTime = LocalTime.of(8, 0),
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val units: Int = 1,
) {
    fun toModel() = MedicationTime(
        minuteOfDay = time.hour * 60 + time.minute,
        daysMask = days.fold(0) { mask, d -> mask or d.bit() },
        units = units,
    )

    companion object {
        fun of(t: MedicationTime) = TimeRow(
            time = LocalTime.of(t.minuteOfDay / 60, t.minuteOfDay % 60),
            days = DayOfWeek.entries.filter { t.daysMask and it.bit() != 0 }.toSet(),
            units = t.units,
        )
    }
}

data class MedicationFormState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val unitsPerBox: String = "",
    val stock: String = "",
    val reorderDays: String = "7",
    val times: List<TimeRow> = listOf(TimeRow()),
    val errors: Set<Field> = emptySet(),
    val finished: Boolean = false,
)

class MedicationEditViewModel(
    private val repository: MedicationRepository,
    private val medicationId: Long?,
) : ViewModel() {
    private val _state = MutableStateFlow(MedicationFormState())
    val state: StateFlow<MedicationFormState> = _state.asStateFlow()
    private var existing: Medication? = null
    private var showErrors = false

    init {
        viewModelScope.launch {
            val loaded = medicationId?.let { repository.get(it) }
            existing = loaded?.medication
            _state.value = if (loaded == null) {
                MedicationFormState(loading = false)
            } else {
                val m = loaded.medication
                MedicationFormState(
                    loading = false,
                    isNew = false,
                    name = m.name,
                    unitsPerBox = m.unitsPerBox.toString(),
                    stock = m.stock.toString(),
                    reorderDays = m.reorderDays.toString(),
                    times = loaded.times.sortedBy { it.minuteOfDay }.map(TimeRow::of),
                )
            }
        }
    }

    private fun digits(s: String, max: Int) = s.filter { it in '0'..'9' }.take(max)

    fun onName(s: String) = edit { copy(name = s.take(MedicationValidator.NAME_MAX)) }
    fun onUnitsPerBox(s: String) = edit {
        val d = digits(s, 3)
        // A new medication usually starts with one full box.
        copy(unitsPerBox = d, stock = if (isNew && (stock.isEmpty() || stock == unitsPerBox)) d else stock)
    }
    fun onStock(s: String) = edit { copy(stock = digits(s, 4)) }
    fun onReorderDays(s: String) = edit { copy(reorderDays = digits(s, 2)) }

    fun addTime() = edit {
        if (times.size >= MedicationValidator.MAX_TIMES) this
        else copy(times = times + TimeRow(time = (times.lastOrNull()?.time ?: LocalTime.of(8, 0)).plusHours(4)))
    }
    fun removeTime(index: Int) = edit { copy(times = times.filterIndexed { i, _ -> i != index }) }
    fun onTime(index: Int, time: LocalTime) = editTime(index) { copy(time = time) }
    fun toggleDay(index: Int, day: DayOfWeek) = editTime(index) { copy(days = if (day in days) days - day else days + day) }
    fun onUnits(index: Int, delta: Int) = editTime(index) {
        copy(units = (units + delta).coerceIn(MedicationValidator.UNITS_PER_DOSE))
    }

    private inline fun editTime(index: Int, crossinline change: TimeRow.() -> TimeRow) =
        edit { copy(times = times.mapIndexed { i, t -> if (i == index) t.change() else t }) }

    private inline fun edit(change: MedicationFormState.() -> MedicationFormState) {
        _state.update { s ->
            val next = s.change()
            if (showErrors) next.copy(errors = validate(next).second) else next
        }
    }

    private fun validate(s: MedicationFormState) = MedicationValidator.validate(
        MedicationValidator.Input(s.name, s.unitsPerBox, s.stock, s.reorderDays, s.times.map { it.toModel() }),
    )

    fun save() {
        val s = _state.value
        val (valid, errors) = validate(s)
        if (valid == null) {
            showErrors = true
            _state.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            val base = existing
            if (base == null) {
                repository.add(
                    Medication(name = valid.name, unitsPerBox = valid.unitsPerBox, stock = valid.stock, reorderDays = valid.reorderDays, createdAt = 0, updatedAt = 0),
                    valid.times,
                )
            } else {
                repository.update(
                    base.copy(name = valid.name, unitsPerBox = valid.unitsPerBox, stock = valid.stock, reorderDays = valid.reorderDays),
                    valid.times,
                )
            }
            _state.update { it.copy(finished = true) }
        }
    }

    fun delete() {
        val id = existing?.id ?: return
        viewModelScope.launch {
            repository.delete(id)
            _state.update { it.copy(finished = true) }
        }
    }

    companion object {
        fun factory(repository: MedicationRepository, id: Long?): ViewModelProvider.Factory = viewModelFactory {
            initializer { MedicationEditViewModel(repository, id) }
        }
    }
}
