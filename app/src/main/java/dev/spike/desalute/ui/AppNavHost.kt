package dev.spike.desalute.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.spike.desalute.AppContainer
import dev.spike.desalute.ui.diary.DiaryScreen
import dev.spike.desalute.ui.settings.SettingsScreen
import dev.spike.desalute.ui.settings.SettingsViewModel

object Routes {
    const val DIARY = "diary"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.DIARY) {
        composable(Routes.DIARY) {
            DiaryScreen(onOpenSettings = { navController.navigate(Routes.SETTINGS) })
        }
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
            SettingsScreen(viewModel = vm, onBack = { navController.popBackStack() })
        }
    }
}
