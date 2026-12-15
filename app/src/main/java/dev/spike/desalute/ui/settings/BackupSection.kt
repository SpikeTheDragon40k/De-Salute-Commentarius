package dev.spike.desalute.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.backup.BackupCrypto
import dev.spike.desalute.backup.BackupException
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.ui.components.dateFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Shown in Settings. [onBeforePicker] lets the diary stay unlocked while the system picker is open. */
@Composable
fun BackupSection(settings: AppSettings, viewModel: BackupViewModel, onBeforePicker: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val dates = dateFormatter()
    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        viewModel::onCreateTarget,
    )
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), viewModel::onRestoreSource)

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val last = settings.lastBackupAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        when {
            last == null -> Warning(stringResource(R.string.backup_none_warning))
            last.isBefore(LocalDate.now().minusMonths(3)) ->
                Warning(stringResource(R.string.backup_old_warning, last.format(dates)))
            else -> Text(stringResource(R.string.backup_last, last.format(dates)), style = MaterialTheme.typography.bodyLarge)
        }
        if (s.busy) {
            CircularProgressIndicator()
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = {
                    onBeforePicker()
                    createDoc.launch("desalute-backup-${LocalDate.now()}.dsc")
                }) { Text(stringResource(R.string.backup_create)) }
                OutlinedButton(onClick = {
                    onBeforePicker()
                    openDoc.launch(arrayOf("*/*"))
                }) { Text(stringResource(R.string.backup_restore)) }
            }
        }
        s.outcome?.let { outcome ->
            val (text, isError) = when (outcome) {
                BackupOutcome.Created -> stringResource(R.string.backup_created) to false
                is BackupOutcome.Restored -> pluralStringResource(R.plurals.backup_restored, outcome.count, outcome.count) to false
                is BackupOutcome.Failed -> stringResource(outcome.reason.messageRes()) to true
            }
            Text(
                text,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    s.asking?.let { mode ->
        PassphraseDialog(mode, onCancel = viewModel::cancelPassphrase, onSubmit = viewModel::submitPassphrase)
    }
    s.preview?.let { preview ->
        val zone = ZoneId.systemDefault()
        fun day(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().format(dates) } ?: "–"
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                val meds = if (preview.medicationCount > 0) {
                    pluralStringResource(R.plurals.backup_restore_meds, preview.medicationCount, preview.medicationCount)
                } else {
                    stringResource(R.string.backup_restore_no_meds)
                }
                Text(
                    pluralStringResource(
                        R.plurals.backup_restore_confirm_body,
                        preview.entryCount,
                        preview.entryCount,
                        day(preview.firstMeasuredAt),
                        day(preview.lastMeasuredAt),
                        day(preview.payload.createdAt),
                    ) + "\n\n" + meds,
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRestore) { Text(stringResource(R.string.backup_restore_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelRestore) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private fun BackupException.Reason?.messageRes(): Int = when (this) {
    BackupException.Reason.NOT_A_BACKUP -> R.string.backup_error_not_backup
    BackupException.Reason.UNSUPPORTED_VERSION -> R.string.backup_error_version
    BackupException.Reason.DAMAGED, BackupException.Reason.TOO_LARGE -> R.string.backup_error_damaged
    BackupException.Reason.AUTHENTICATION_FAILED -> R.string.backup_error_passphrase
    BackupException.Reason.INVALID_CONTENT -> R.string.backup_error_content
    null -> R.string.backup_error_io
}

@Composable
private fun Warning(text: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PassphraseDialog(mode: PassphraseMode, onCancel: () -> Unit, onSubmit: (CharArray) -> Unit) {
    val first = rememberTextFieldState()
    val second = rememberTextFieldState()
    var tried by remember { mutableStateOf(false) }
    val creating = mode == PassphraseMode.CREATE
    val tooShort = creating && first.text.length < BackupCrypto.MIN_PASSPHRASE_LENGTH
    val mismatch = creating && first.text.toString() != second.text.toString()
    val valid = first.text.isNotEmpty() && !tooShort && !mismatch

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(stringResource(if (creating) R.string.backup_passphrase_create_title else R.string.backup_passphrase_restore_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (creating) Text(stringResource(R.string.backup_passphrase_create_body), style = MaterialTheme.typography.bodyMedium)
                PassphraseField(first, stringResource(R.string.backup_passphrase),
                    if (tried && tooShort) stringResource(R.string.backup_passphrase_too_short, BackupCrypto.MIN_PASSPHRASE_LENGTH) else null)
                if (creating) {
                    PassphraseField(second, stringResource(R.string.backup_passphrase_repeat),
                        if (tried && !tooShort && mismatch) stringResource(R.string.backup_passphrase_mismatch) else null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                tried = true
                if (valid) {
                    // Copied char by char so no extra String of the passphrase is created here.
                    val chars = CharArray(first.text.length) { first.text[it] }
                    first.clearText()
                    second.clearText()
                    onSubmit(chars)
                }
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PassphraseField(state: TextFieldState, label: String, error: String?) {
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(),
    )
}
