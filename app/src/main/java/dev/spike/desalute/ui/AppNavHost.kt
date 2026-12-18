package dev.spike.desalute.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.spike.desalute.AppContainer
import dev.spike.desalute.security.AutoLock
import dev.spike.desalute.security.Session
import dev.spike.desalute.ui.export.ExportScreen
import dev.spike.desalute.ui.legio.LegioScreen
import dev.spike.desalute.ui.export.ExportViewModel
import dev.spike.desalute.ui.diary.DiaryScreen
import dev.spike.desalute.ui.diary.DiaryViewModel
import dev.spike.desalute.ui.entry.EntryScreen
import dev.spike.desalute.ui.entry.EntryViewModel
import dev.spike.desalute.ui.medication.MedicationEditScreen
import dev.spike.desalute.ui.medication.MedicationEditViewModel
import dev.spike.desalute.ui.medication.MedicationsScreen
import dev.spike.desalute.ui.medication.MedicationsViewModel
import dev.spike.desalute.ui.medication.StockScreen
import dev.spike.desalute.ui.charts.ChartsScreen
import dev.spike.desalute.ui.charts.ChartsViewModel
import dev.spike.desalute.data.StockView
import dev.spike.desalute.backup.BackupManager
import dev.spike.desalute.ui.components.AppLocales
import dev.spike.desalute.ui.settings.BackupViewModel
import kotlinx.coroutines.launch
import dev.spike.desalute.ui.settings.LicencesScreen
import dev.spike.desalute.ui.settings.SettingsScreen
import dev.spike.desalute.ui.settings.SettingsViewModel

object Routes {
    const val DIARY = "diary"
    const val SETTINGS = "settings"
    const val EXPORT = "export"
    const val LEGIO = "legio"
    const val LICENCES = "licences"
    const val MEDICATIONS = "medications"
    const val STOCK = "stock"
    const val CHARTS = "charts"
    const val NEW_MEDICATION = "medication/new"
    const val EDIT_MEDICATION = "medication/{id}"
    const val NEW_ENTRY = "entry/new"
    const val EDIT_ENTRY = "entry/{id}"

    fun editEntry(id: Long) = "entry/$id"

    fun editMedication(id: Long) = "medication/$id"
}

@Composable
fun AppNavHost(container: AppContainer, session: Session) {
    val navController = rememberNavController()
    val pendingAddEntry by container.pendingAddEntry.collectAsStateWithLifecycle()
    LaunchedEffect(pendingAddEntry) {
        if (pendingAddEntry) {
            container.pendingAddEntry.value = false
            navController.navigate(Routes.NEW_ENTRY) { launchSingleTop = true }
        }
    }
    val pendingOpenMedications by container.pendingOpenMedications.collectAsStateWithLifecycle()
    LaunchedEffect(pendingOpenMedications) {
        if (pendingOpenMedications) {
            container.pendingOpenMedications.value = false
            navController.navigate(Routes.MEDICATIONS) { launchSingleTop = true }
        }
    }
    NavHost(navController = navController, startDestination = Routes.DIARY) {
        composable(Routes.DIARY) {
            val vm: DiaryViewModel = viewModel(factory = DiaryViewModel.factory(session.entries, container.currentSettings, container.clock))
            DiaryScreen(
                viewModel = vm,
                onAddEntry = { navController.navigate(Routes.NEW_ENTRY) },
                onOpenEntry = { navController.navigate(Routes.editEntry(it)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenExport = { navController.navigate(Routes.EXPORT) },
                onOpenMedications = { navController.navigate(Routes.MEDICATIONS) },
                onOpenLegio = { navController.navigate(Routes.LEGIO) },
                onOpenCharts = { navController.navigate(Routes.CHARTS) },
            )
        }
        composable(Routes.NEW_ENTRY) {
            val vm: EntryViewModel = viewModel(factory = EntryViewModel.factory(session.entries, null, container.clock))
            EntryScreen(vm, onClose = { navController.popBackStack() })
        }
        composable(
            Routes.EDIT_ENTRY,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getLong("id")
            val vm: EntryViewModel = viewModel(factory = EntryViewModel.factory(session.entries, id, container.clock))
            EntryScreen(vm, onClose = { navController.popBackStack() })
        }
        composable(Routes.LEGIO) {
            val settings by container.currentSettings.collectAsStateWithLifecycle()
            LegioScreen(
                best = settings?.legioBest ?: 0,
                onScore = { score ->
                    container.appScope.launch {
                        container.settings.update { if (score > it.legioBest) it.copy(legioBest = score) else it }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.EXPORT) {
            val vm: ExportViewModel = viewModel(
                factory = ExportViewModel.factory(container.appContext as android.app.Application, session.entries, session.medications, container.settings, container.clock),
            )
            ExportScreen(
                viewModel = vm,
                onBeforeShare = { container.autoLock.allowNextAbsence(AutoLock.OWN_ACTIVITY_ALLOWANCE_MS) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.CHARTS) {
            val vm: ChartsViewModel = viewModel(factory = ChartsViewModel.factory(session.entries, container.clock))
            ChartsScreen(vm, onOpenExport = { navController.navigate(Routes.EXPORT) }, onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
            val backupVm: BackupViewModel = viewModel(
                factory = BackupViewModel.factory(
                    container.appContext as android.app.Application,
                    BackupManager(session.entries, session.medications, container.settings, container.clock),
                    onRestored = { restored ->
                        AppLocales.apply(container.appContext, restored.language)
                        container.appScope.launch { container.reminderScheduler.sync() }
                    },
                ),
            )
            SettingsScreen(
                viewModel = vm,
                backupViewModel = backupVm,
                onBeforePicker = { container.autoLock.allowNextAbsence(AutoLock.OWN_ACTIVITY_ALLOWANCE_MS) },
                onOpenLicences = { navController.navigate(Routes.LICENCES) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.MEDICATIONS) {
            val vm: MedicationsViewModel = viewModel(factory = MedicationsViewModel.factory(session.medications, container.clock))
            MedicationsScreen(
                viewModel = vm,
                onAdd = { navController.navigate(Routes.NEW_MEDICATION) },
                onEdit = { navController.navigate(Routes.editMedication(it)) },
                onBack = { navController.popBackStack() },
                doseReminders = container.currentSettings.collectAsStateWithLifecycle().value?.doseReminders ?: true,
                onOpenStock = { navController.navigate(Routes.STOCK) },
            )
        }
        composable(Routes.STOCK) {
            val vm: MedicationsViewModel = viewModel(factory = MedicationsViewModel.factory(session.medications, container.clock))
            StockScreen(
                viewModel = vm,
                view = container.currentSettings.collectAsStateWithLifecycle().value?.stockView ?: StockView.LIST,
                onEdit = { navController.navigate(Routes.editMedication(it)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.NEW_MEDICATION) {
            val vm: MedicationEditViewModel = viewModel(factory = MedicationEditViewModel.factory(session.medications, null))
            MedicationEditScreen(vm, onClose = { navController.popBackStack() })
        }
        composable(
            Routes.EDIT_MEDICATION,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getLong("id")
            val vm: MedicationEditViewModel = viewModel(factory = MedicationEditViewModel.factory(session.medications, id))
            MedicationEditScreen(vm, onClose = { navController.popBackStack() })
        }
        composable(Routes.LICENCES) {
            LicencesScreen(onBack = { navController.popBackStack() })
        }
    }
}
