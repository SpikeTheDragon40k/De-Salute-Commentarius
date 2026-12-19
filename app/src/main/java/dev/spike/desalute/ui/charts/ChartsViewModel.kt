package dev.spike.desalute.ui.charts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.export.Chart
import dev.spike.desalute.export.Charts
import dev.spike.desalute.export.DateRange
import dev.spike.desalute.export.RangePreset
import dev.spike.desalute.export.ReportBuilder
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ChartsUi(val preset: RangePreset, val charts: List<Chart>)

class ChartsViewModel(repository: EntryRepository, private val clock: () -> Clock) : ViewModel() {
    private val preset = MutableStateFlow(RangePreset.LAST_3_MONTHS)
    val selected: StateFlow<RangePreset> = preset.asStateFlow()

    /** Null while loading. */
    val ui: StateFlow<ChartsUi?> = combine(repository.observeAll(), preset) { entries, p ->
        val today = LocalDate.now(clock())
        val range = DateRange.of(p, today, today, today)
        // Nothing is required here: the charts only need the entries in the period.
        val model = ReportBuilder.build(entries, range, today, required = emptySet())
        ChartsUi(p, Charts.build(model.entries))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(p: RangePreset) {
        if (p != RangePreset.CUSTOM) preset.value = p
    }

    companion object {
        fun factory(repository: EntryRepository, clock: () -> Clock): ViewModelProvider.Factory =
            viewModelFactory { initializer { ChartsViewModel(repository, clock) } }
    }
}
