package dev.spike.desalute.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.spike.desalute.R
import dev.spike.desalute.ui.lock.BusyButton
import dev.spike.desalute.ui.lock.GateBody
import dev.spike.desalute.ui.lock.GateColumn
import dev.spike.desalute.ui.lock.GateError
import dev.spike.desalute.ui.lock.GateTitle

/** First run: what the app does, how it protects data, and the one-time backup note. */
@Composable
fun SetupScreen(busy: Boolean, error: String?, onContinue: () -> Unit) {
    GateColumn {
        GateTitle(stringResource(R.string.setup_title))
        GateBody(stringResource(R.string.setup_what))
        GateBody(stringResource(R.string.setup_privacy))
        GateBody(stringResource(R.string.setup_lock))
        GateBody(stringResource(R.string.setup_backup))
        GateBody(stringResource(R.string.setup_not_medical))
        GateError(error)
        BusyButton(stringResource(R.string.setup_continue), busy, onContinue)
    }
}
