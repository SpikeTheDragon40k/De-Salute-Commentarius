package dev.spike.desalute

import dev.spike.desalute.ui.theme.ThemeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual dependency wiring for the whole app. One instance lives in [DeSaluteApp].
 *
 * The theme choice is held in memory until the encrypted settings store arrives.
 */
class AppContainer {
    private val _themeOption = MutableStateFlow(ThemeOption.SYSTEM)
    val themeOption: StateFlow<ThemeOption> = _themeOption.asStateFlow()

    fun setThemeOption(option: ThemeOption) {
        _themeOption.value = option
    }
}
