package dev.spike.desalute.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.AppContainer
import dev.spike.desalute.ui.theme.ThemeOption
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val themeOption: StateFlow<ThemeOption> = container.themeOption

    fun selectTheme(option: ThemeOption) = container.setThemeOption(option)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container) }
        }
    }
}
