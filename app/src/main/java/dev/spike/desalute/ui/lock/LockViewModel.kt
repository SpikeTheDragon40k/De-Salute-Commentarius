package dev.spike.desalute.ui.lock

import android.app.Activity
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.AppContainer
import dev.spike.desalute.security.AuthResult
import dev.spike.desalute.security.BiometricAuthenticator
import dev.spike.desalute.security.LockManager
import dev.spike.desalute.security.technicalDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class LockUiState(val busy: Boolean = false, val error: String? = null)

class LockViewModel(
    private val lockManager: LockManager,
    private val authenticator: BiometricAuthenticator,
) : ViewModel() {
    private val _ui = MutableStateFlow(LockUiState())
    val ui: StateFlow<LockUiState> = _ui.asStateFlow()

    /** Opens the unlock prompt by itself when the app comes to the foreground. */
    val autoPrompt = AutoPrompt()

    /** Runs in the caller's (screen's) scope so leaving the screen cancels the prompt. */
    suspend fun setUp(activity: Activity, title: String, subtitle: String) = run {
        when (val p = lockManager.prepareSetup()) {
            is LockManager.Prepared.Ready -> authorise(activity, p.cipher, title, subtitle) { lockManager.completeSetup(it) }
            is LockManager.Prepared.Failed -> showError(p.detail)
            LockManager.Prepared.NotNow -> Unit
        }
    }

    suspend fun unlock(activity: Activity, title: String, subtitle: String) = run {
        when (val p = lockManager.prepareUnlock()) {
            is LockManager.Prepared.Ready -> authorise(activity, p.cipher, title, subtitle) { lockManager.completeUnlock(it) }
            is LockManager.Prepared.Failed -> showError(p.detail)
            LockManager.Prepared.NotNow -> Unit
        }
    }

    fun retryAfterFailure() = lockManager.retryAfterFailure()

    private fun showError(detail: String) {
        _ui.value = _ui.value.copy(error = detail)
    }

    suspend fun startOver() = run { withContext(Dispatchers.IO) { lockManager.startOver() } }

    fun refresh() = lockManager.refresh()

    private suspend inline fun run(block: () -> Unit) {
        if (_ui.value.busy) return
        _ui.value = LockUiState(busy = true)
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // Last line of defence: an unexpected error is shown, never a crash.
            showError(t.technicalDetail())
        } finally {
            _ui.value = _ui.value.copy(busy = false)
        }
    }

    private suspend fun authorise(
        activity: Activity,
        cipher: javax.crypto.Cipher,
        title: String,
        subtitle: String,
        complete: (javax.crypto.Cipher) -> Unit,
    ) {
        autoPrompt.promptStarted()
        val result = try {
            authenticator.authenticate(activity, cipher, title, subtitle)
        } finally {
            autoPrompt.promptEnded(SystemClock.elapsedRealtime())
        }
        when (result) {
            is AuthResult.Success -> withContext(Dispatchers.IO) { complete(result.cipher) }
            AuthResult.Cancelled -> Unit
            is AuthResult.Error -> _ui.value = _ui.value.copy(error = result.message)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LockViewModel(container.lockManager, container.authenticator) }
        }
    }
}
