package dev.spike.desalute.ui.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.WeekProgress
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DiaryViewModel(
    repository: EntryRepository,
    clock: () -> Clock,
) : ViewModel() {
    data class DiaryUi(val rows: List<DiaryRow>, val week: WeekProgress)

    /** Null while loading. */
    val ui: StateFlow<DiaryUi?> = repository.observeAll()
        .map { entries ->
            val today = LocalDate.now(clock())
            DiaryUi(buildDiaryRows(entries, today), WeekProgress.of(entries, today))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(repository: EntryRepository, clock: () -> Clock): ViewModelProvider.Factory =
            viewModelFactory { initializer { DiaryViewModel(repository, clock) } }
    }
}
