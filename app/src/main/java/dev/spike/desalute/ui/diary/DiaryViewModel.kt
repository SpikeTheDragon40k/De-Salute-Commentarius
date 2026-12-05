package dev.spike.desalute.ui.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.data.WeekProgress
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn

class DiaryViewModel(
    repository: EntryRepository,
    settings: Flow<AppSettings?>,
    clock: () -> Clock,
) : ViewModel() {
    /** [week] is null when nothing is required each week. */
    data class DiaryUi(val rows: List<DiaryRow>, val week: WeekProgress?, val required: Set<RequiredMeasure>)

    /** Null while loading. */
    val ui: StateFlow<DiaryUi?> = combine(repository.observeAll(), settings.filterNotNull()) { entries, s ->
        val today = LocalDate.now(clock())
        DiaryUi(
            rows = buildDiaryRows(entries, today, s.requiredMeasures),
            week = WeekProgress.of(entries, today, s.requiredMeasures),
            required = s.requiredMeasures,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(repository: EntryRepository, settings: Flow<AppSettings?>, clock: () -> Clock): ViewModelProvider.Factory =
            viewModelFactory { initializer { DiaryViewModel(repository, settings, clock) } }
    }
}
