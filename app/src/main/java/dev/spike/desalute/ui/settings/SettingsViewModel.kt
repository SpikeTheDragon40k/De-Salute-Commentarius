package dev.spike.desalute.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.AppContainer
import dev.spike.desalute.data.AppLanguage
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.AutoLockTimeout
import dev.spike.desalute.data.ReminderFrequency
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.data.SettingsRepository
import dev.spike.desalute.data.StockView
import dev.spike.desalute.reminder.ReminderScheduler
import dev.spike.desalute.ui.components.AppLocales
import dev.spike.desalute.ui.theme.ThemeOption
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val scheduler: ReminderScheduler,
    val settings: StateFlow<AppSettings?>,
    private val applyLanguage: (AppLanguage) -> Unit,
    currentLanguage: () -> AppLanguage,
) : ViewModel() {
    init {
        // The language can also be changed in the system settings; keep ours in step for backups.
        val inEffect = currentLanguage()
        update { if (it.language != inEffect) it.copy(language = inEffect) else it }
    }

    fun selectLanguage(language: AppLanguage) {
        update { it.copy(language = language) }
        applyLanguage(language)
    }

    fun unlockRomanus() = update { it.copy(romanusUnlocked = true) }

    /** Typing SPQR as the PDF name unlocks Lingua Latina; the name itself is cleared. */
    fun unlockLatin() = update { it.copy(latinUnlocked = true, pdfName = "") }

    fun selectTheme(option: ThemeOption) = update { it.copy(theme = option) }

    fun setPdfName(name: String) = update { it.copy(pdfName = name.take(80)) }

    fun selectAutoLock(timeout: AutoLockTimeout) = update { it.copy(autoLock = timeout) }

    fun setReminderEnabled(enabled: Boolean) = update(reschedule = true) { it.copy(reminderEnabled = enabled) }

    fun setReminderDay(day: DayOfWeek) = update(reschedule = true) { it.copy(reminderDay = day) }

    fun setReminderTime(time: LocalTime) = update(reschedule = true) { it.copy(reminderTime = time) }

    fun setReminderFrequency(frequency: ReminderFrequency) =
        update(reschedule = true) { it.copy(reminderFrequency = frequency) }

    /** Chosen days: toggles a day, but never removes the last one. */
    fun toggleReminderDay(day: DayOfWeek) = update(reschedule = true) {
        val days = if (day in it.reminderDays) it.reminderDays - day else it.reminderDays + day
        if (days.isEmpty()) it else it.copy(reminderDays = days)
    }

    fun toggleRequiredMeasure(measure: RequiredMeasure) = update {
        val required = if (measure in it.requiredMeasures) it.requiredMeasures - measure else it.requiredMeasures + measure
        it.copy(requiredMeasures = required)
    }

    fun setSameTimeEveryDay(same: Boolean) = update(reschedule = true) { it.copy(sameTimeEveryDay = same) }

    fun setDayTime(day: DayOfWeek, time: LocalTime) =
        update(reschedule = true) { it.copy(dayTimes = it.dayTimes + (day to time)) }

    /** The dose plan follows these by itself (see AppContainer.startDosePlanSync). */
    fun setDoseReminders(enabled: Boolean) = update { it.copy(doseReminders = enabled) }

    fun setDoseShowNames(show: Boolean) = update { it.copy(doseShowNames = show) }

    fun selectStockView(view: StockView) = update { it.copy(stockView = view) }

    /** First-run reminder step: save the choice and never show the step again. */
    fun finishReminderOnboarding(enabled: Boolean) = update(reschedule = true) {
        it.copy(reminderEnabled = enabled, reminderOnboardingDone = true)
    }

    private fun update(reschedule: Boolean = false, change: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.update(change)
            if (reschedule) scheduler.sync()
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    repository = container.settings,
                    scheduler = container.reminderScheduler,
                    settings = container.currentSettings,
                    applyLanguage = { AppLocales.apply(container.appContext, it) },
                    currentLanguage = { AppLocales.current(container.appContext) },
                )
            }
        }
    }
}
