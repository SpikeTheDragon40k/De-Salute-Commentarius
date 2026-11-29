package dev.spike.desalute.ui.lock

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import dev.spike.desalute.R
import dev.spike.desalute.security.AuthResult
import dev.spike.desalute.security.BiometricAuthenticator
import dev.spike.desalute.security.LockManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shown once, right after the diary was unlocked with the version 1 key: one more confirmation
 * re-wraps the passphrase with the current key. Cancelling is harmless; it is offered again at the
 * next unlock.
 */
@Composable
fun KeyUpgrade(lockManager: LockManager, authenticator: BiometricAuthenticator) {
    val activity = LocalActivity.current ?: return
    val title = stringResource(R.string.prompt_upgrade_title)
    val subtitle = stringResource(R.string.prompt_upgrade_subtitle)
    LaunchedEffect(Unit) {
        if (!lockManager.hasPendingKeyUpgrade) return@LaunchedEffect
        val prepared = withContext(Dispatchers.IO) { lockManager.prepareKeyUpgrade() }
        if (prepared !is LockManager.Prepared.Ready) return@LaunchedEffect
        try {
            when (val result = authenticator.authenticate(activity, prepared.cipher, title, subtitle)) {
                is AuthResult.Success -> withContext(Dispatchers.IO) { lockManager.completeKeyUpgrade(result.cipher) }
                else -> lockManager.abandonKeyUpgrade()
            }
        } finally {
            if (lockManager.hasPendingKeyUpgrade) lockManager.abandonKeyUpgrade()
        }
    }
}
