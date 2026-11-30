package dev.spike.desalute.ui.lock

import androidx.activity.compose.LocalActivity
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.spike.desalute.AppContainer
import dev.spike.desalute.R
import dev.spike.desalute.security.LockState
import dev.spike.desalute.ui.onboarding.SetupScreen
import dev.spike.desalute.ui.theme.LocalPalette
import dev.spike.desalute.ui.theme.Palette
import dev.spike.desalute.ui.theme.RomanDays
import java.time.LocalDate
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch

/** Everything shown while the diary is not open. */
@Composable
fun LockGate(state: LockState, container: AppContainer) {
    val vm: LockViewModel = viewModel(factory = LockViewModel.factory(container))
    val ui by vm.ui.collectAsStateWithLifecycle()
    val activity = LocalActivity.current ?: return
    val scope = rememberCoroutineScope()

    when (state) {
        LockState.NeedsSetup -> {
            val title = stringResource(R.string.prompt_setup_title)
            val subtitle = stringResource(R.string.prompt_subtitle)
            SetupScreen(busy = ui.busy, error = ui.error) {
                scope.launch { vm.setUp(activity, title, subtitle) }
            }
        }
        LockState.NoDeviceLock -> NoDeviceLockScreen(onRecheck = vm::refresh)
        LockState.Locked -> {
            val title = stringResource(R.string.prompt_unlock_title)
            val subtitle = stringResource(R.string.prompt_subtitle)
            val unlock = { scope.launch { vm.unlock(activity, title, subtitle) }; Unit }
            // Open the prompt by itself when the app comes to the foreground (once; see AutoPrompt).
            LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.autoPrompt.onStart() }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (!ui.busy && vm.autoPrompt.take(SystemClock.elapsedRealtime())) unlock()
            }
            LockScreen(busy = ui.busy, error = ui.error, legacyKey = container.lockManager.usesLegacyKey(), onUnlock = unlock)
        }
        is LockState.KeyLost -> KeyLostScreen(busy = ui.busy) { scope.launch { vm.startOver() } }
        is LockState.OpenFailed -> OpenFailedScreen(state.detail, onRetry = vm::retryAfterFailure)
        is LockState.Unlocked -> Unit
    }
}

@Composable
fun GateColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun GateTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
}

@Composable
fun GateBody(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Selectable, so the technical detail can be copied into a bug report. */
@Composable
fun GateError(error: String?) {
    if (error != null) {
        SelectionContainer {
            Text(
                stringResource(R.string.auth_error, error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OpenFailedScreen(detail: String, onRetry: () -> Unit) {
    GateColumn {
        GateTitle(stringResource(R.string.openfailed_title))
        GateBody(stringResource(R.string.openfailed_body))
        SelectionContainer {
            Text(
                stringResource(R.string.openfailed_detail, detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.openfailed_retry))
        }
    }
}

@Composable
fun BusyButton(text: String, busy: Boolean, onClick: () -> Unit) {
    if (busy) {
        CircularProgressIndicator()
    } else {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }
    }
}

@Composable
private fun LockScreen(busy: Boolean, error: String?, legacyKey: Boolean, onUnlock: () -> Unit) {
    GateColumn {
        if (LocalPalette.current == Palette.ROMANUS) {
            androidx.compose.material3.Icon(
                painterResource(R.drawable.ic_laurel),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(width = 96.dp, height = 48.dp),
            )
        }
        GateTitle(stringResource(R.string.app_name))
        if (RomanDays.isIdesOfMarch(LocalDate.now())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    painterResource(R.drawable.ic_pugio),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    stringResource(R.string.ides_lock),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        GateBody(stringResource(R.string.lock_body))
        GateError(error)
        if (error != null && legacyKey) GateBody(stringResource(R.string.lock_legacy_key_hint))
        BusyButton(stringResource(R.string.lock_unlock), busy, onUnlock)
    }
}

@Composable
private fun NoDeviceLockScreen(onRecheck: () -> Unit) {
    val context = LocalContext.current
    GateColumn {
        GateTitle(stringResource(R.string.nolock_title))
        GateBody(stringResource(R.string.nolock_body))
        Button(
            onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.nolock_open_settings)) }
        OutlinedButton(onClick = onRecheck, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.nolock_recheck))
        }
    }
}

@Composable
private fun KeyLostScreen(busy: Boolean, onStartOver: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    GateColumn {
        GateTitle(stringResource(R.string.keylost_title))
        GateBody(stringResource(R.string.keylost_body))
        GateBody(stringResource(R.string.keylost_restore_hint))
        BusyButton(stringResource(R.string.keylost_start_over), busy) { confirming = true }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.keylost_confirm_title)) },
            text = { Text(stringResource(R.string.keylost_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onStartOver()
                }) { Text(stringResource(R.string.keylost_confirm_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
