package dev.spike.desalute.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.spike.desalute.R
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.ui.lock.GateBody
import dev.spike.desalute.ui.lock.GateColumn
import dev.spike.desalute.ui.lock.GateTitle
import dev.spike.desalute.ui.settings.ReminderControls
import dev.spike.desalute.ui.settings.RequiredMeasureChips
import dev.spike.desalute.ui.settings.SettingsViewModel

/** Second first-run step, shown once after the diary is created: pick the reminder day and time. */
@Composable
fun ReminderSetupScreen(settings: AppSettings, viewModel: SettingsViewModel) {
    var asked by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Saved either way: if notifications are refused, Settings shows how to allow them.
        viewModel.finishReminderOnboarding(enabled = true)
    }
    GateColumn {
        GateTitle(stringResource(R.string.reminder_setup_title))
        GateBody(stringResource(R.string.reminder_setup_body))
        RequiredMeasureChips(settings.requiredMeasures, viewModel::toggleRequiredMeasure, Modifier.fillMaxWidth())
        ReminderControls(
            day = settings.reminderDay,
            time = settings.reminderTime,
            onDay = viewModel::setReminderDay,
            onTime = viewModel::setReminderTime,
        )
        Button(
            onClick = {
                if (!asked) {
                    asked = true
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.reminder_setup_turn_on)) }
        TextButton(onClick = { viewModel.finishReminderOnboarding(enabled = false) }) {
            Text(stringResource(R.string.reminder_setup_skip))
        }
    }
}
