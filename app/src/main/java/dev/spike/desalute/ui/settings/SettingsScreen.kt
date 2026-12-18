package dev.spike.desalute.ui.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.clickable
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.AppLanguage
import dev.spike.desalute.data.AutoLockTimeout
import dev.spike.desalute.data.StockView
import dev.spike.desalute.reminder.ReminderNotifications
import dev.spike.desalute.ui.theme.ThemeOption

@StringRes
private fun ThemeOption.labelRes(): Int = when (this) {
    ThemeOption.SYSTEM -> R.string.theme_system
    ThemeOption.LIGHT -> R.string.theme_light
    ThemeOption.DARK -> R.string.theme_dark
    ThemeOption.DRACULA -> R.string.theme_dracula
    ThemeOption.ROMANUS -> R.string.theme_romanus
}

@StringRes
private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.ITALIAN -> R.string.language_italian
    AppLanguage.LATIN -> R.string.language_latin
}

@StringRes
private fun StockView.labelRes(): Int = when (this) {
    StockView.LIST -> R.string.stock_view_list
    StockView.SHELF -> R.string.stock_view_shelf
}

private fun AutoLockTimeout.labelRes(): Int = when (this) {
    AutoLockTimeout.IMMEDIATELY -> R.string.autolock_immediately
    AutoLockTimeout.ONE_MINUTE -> R.string.autolock_one_minute
    AutoLockTimeout.FIVE_MINUTES -> R.string.autolock_five_minutes
}

private fun canScheduleExact(context: Context): Boolean =
    context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

@Composable
private fun SwitchRow(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    backupViewModel: BackupViewModel,
    onBeforePicker: () -> Unit,
    onOpenLicences: () -> Unit,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val context = LocalContext.current
    val unlockedText = stringResource(R.string.latin_unlocked)
    var notificationsAllowed by remember { mutableStateOf(ReminderNotifications.canNotify(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(canScheduleExact(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = ReminderNotifications.canNotify(context)
        exactAlarmsAllowed = canScheduleExact(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(R.string.settings_section_backup)
            BackupSection(s, backupViewModel, onBeforePicker)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_reminder)
            RequiredMeasureChips(
                selected = s.requiredMeasures,
                onToggle = viewModel::toggleRequiredMeasure,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = s.reminderEnabled,
                        role = Role.Switch,
                        onValueChange = viewModel::setReminderEnabled,
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.reminder_weekly),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = s.reminderEnabled, onCheckedChange = null)
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                ReminderFrequencyControls(
                    s = s,
                    onFrequency = viewModel::setReminderFrequency,
                    onWeeklyDay = viewModel::setReminderDay,
                    onToggleDay = viewModel::toggleReminderDay,
                    onTime = viewModel::setReminderTime,
                    onSameTime = viewModel::setSameTimeEveryDay,
                    onDayTime = viewModel::setDayTime,
                    enabled = s.reminderEnabled,
                )
                if (s.reminderEnabled && !notificationsAllowed) {
                    Text(
                        stringResource(R.string.reminder_notifications_off),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }) { Text(stringResource(R.string.reminder_open_notification_settings)) }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_doses)
            SwitchRow(R.string.dose_reminders_switch, s.doseReminders, viewModel::setDoseReminders)
            SwitchRow(R.string.dose_show_names, s.doseShowNames, viewModel::setDoseShowNames, enabled = s.doseReminders)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    stringResource(R.string.dose_show_names_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.doseReminders && !exactAlarmsAllowed) {
                    Text(
                        stringResource(R.string.dose_exact_off),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)),
                        )
                    }) { Text(stringResource(R.string.dose_exact_open)) }
                }
                if (s.doseReminders && !notificationsAllowed) {
                    Text(
                        stringResource(R.string.dose_notifications_off),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }) { Text(stringResource(R.string.reminder_open_notification_settings)) }
                }
            }

            Text(
                text = stringResource(R.string.stock_view_setting),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            RadioGroup(StockView.entries, s.stockView, { it.labelRes() }, viewModel::selectStockView)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_reports)
            var pdfName by remember { mutableStateOf(s.pdfName) }
            val latinToast = remember { Toast.makeText(context, unlockedText, Toast.LENGTH_LONG) }
            OutlinedTextField(
                value = pdfName,
                onValueChange = {
                    if (!s.latinUnlocked && it.trim().equals("SPQR", ignoreCase = true)) {
                        pdfName = ""
                        viewModel.unlockLatin()
                        latinToast.show()
                    } else {
                        pdfName = it.take(80)
                        viewModel.setPdfName(pdfName)
                    }
                },
                label = { Text(stringResource(R.string.settings_pdf_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_security)
            Text(
                text = stringResource(R.string.settings_autolock),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            RadioGroup(AutoLockTimeout.entries, s.autoLock, { it.labelRes() }, viewModel::selectAutoLock)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_appearance)
            Text(
                text = stringResource(R.string.settings_theme),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            RadioGroup(ThemeOption.available(s.romanusUnlocked), s.theme, { it.labelRes() }, viewModel::selectTheme)
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            RadioGroup(
                AppLanguage.entries.filter { it != AppLanguage.LATIN || s.latinUnlocked },
                s.language,
                { it.labelRes() },
                viewModel::selectLanguage,
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_about)
            AboutSection(romanusUnlocked = s.romanusUnlocked, onUnlockRomanus = viewModel::unlockRomanus, onOpenLicences)
        }
    }
}

@Composable
private fun <T> RadioGroup(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = option == selected, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(
                    text = stringResource(label(option)),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun AboutSection(romanusUnlocked: Boolean, onUnlockRomanus: () -> Unit, onOpenLicences: () -> Unit) {
    val context = LocalContext.current
    val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val resources = LocalResources.current
    val counter = remember { VersionTapCounter() }
    var toast by remember { mutableStateOf<Toast?>(null) }
    fun show(text: String) {
        toast?.cancel()
        toast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.about_version, versionName),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null) {
                    when (val r = counter.tap(SystemClock.uptimeMillis(), romanusUnlocked)) {
                        VersionTapCounter.Result.Nothing -> Unit
                        is VersionTapCounter.Result.Countdown -> show(
                            resources.getQuantityString(R.plurals.romanus_countdown, r.remaining, r.remaining),
                        )
                        VersionTapCounter.Result.Unlocked -> {
                            onUnlockRomanus()
                            show(resources.getString(R.string.romanus_unlocked))
                        }
                    }
                }
                .padding(vertical = 4.dp),
        )
        Text(
            text = stringResource(R.string.about_not_medical),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stringResource(R.string.about_as_is),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stringResource(R.string.about_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stringResource(R.string.about_licence),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stringResource(R.string.about_third_party),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(onClick = onOpenLicences, modifier = Modifier.padding(bottom = 16.dp)) {
            Text(stringResource(R.string.licences_title))
        }
    }
}
