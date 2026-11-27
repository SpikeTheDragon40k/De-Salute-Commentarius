package dev.spike.desalute.ui.settings

import android.content.Intent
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.AutoLockTimeout
import dev.spike.desalute.reminder.ReminderNotifications
import dev.spike.desalute.ui.theme.ThemeOption

@StringRes
private fun ThemeOption.labelRes(): Int = when (this) {
    ThemeOption.SYSTEM -> R.string.theme_system
    ThemeOption.LIGHT -> R.string.theme_light
    ThemeOption.DARK -> R.string.theme_dark
    ThemeOption.DRACULA -> R.string.theme_dracula
}

@StringRes
private fun AutoLockTimeout.labelRes(): Int = when (this) {
    AutoLockTimeout.IMMEDIATELY -> R.string.autolock_immediately
    AutoLockTimeout.ONE_MINUTE -> R.string.autolock_one_minute
    AutoLockTimeout.FIVE_MINUTES -> R.string.autolock_five_minutes
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    backupViewModel: BackupViewModel,
    onBeforePicker: () -> Unit,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(ReminderNotifications.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = ReminderNotifications.canNotify(context)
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
                ReminderControls(
                    day = s.reminderDay,
                    time = s.reminderTime,
                    onDay = viewModel::setReminderDay,
                    onTime = viewModel::setReminderTime,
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

            SectionHeader(R.string.settings_section_reports)
            var pdfName by remember { mutableStateOf(s.pdfName) }
            OutlinedTextField(
                value = pdfName,
                onValueChange = {
                    pdfName = it.take(80)
                    viewModel.setPdfName(pdfName)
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
            RadioGroup(ThemeOption.entries, s.theme, { it.labelRes() }, viewModel::selectTheme)

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionHeader(R.string.settings_section_about)
            AboutSection()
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
private fun AboutSection() {
    val context = LocalContext.current
    val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.about_version, versionName),
            style = MaterialTheme.typography.bodyLarge,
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
    }
}
