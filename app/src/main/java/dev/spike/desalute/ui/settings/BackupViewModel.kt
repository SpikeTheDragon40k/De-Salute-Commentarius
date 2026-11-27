package dev.spike.desalute.ui.settings

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.backup.BackupException
import dev.spike.desalute.backup.BackupManager
import dev.spike.desalute.backup.RestorePreview
import dev.spike.desalute.data.AppSettings
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PassphraseMode { CREATE, RESTORE }

sealed interface BackupOutcome {
    data object Created : BackupOutcome
    data class Restored(val count: Int) : BackupOutcome
    data class Failed(val reason: BackupException.Reason?) : BackupOutcome
}

data class BackupUiState(
    val asking: PassphraseMode? = null,
    val busy: Boolean = false,
    val preview: RestorePreview? = null,
    val outcome: BackupOutcome? = null,
)

class BackupViewModel(
    private val app: Application,
    private val manager: BackupManager,
    private val onRestored: (AppSettings) -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()
    private var target: Uri? = null

    fun onCreateTarget(uri: Uri?) {
        if (uri == null) return
        target = uri
        _state.update { it.copy(asking = PassphraseMode.CREATE, outcome = null) }
    }

    fun onRestoreSource(uri: Uri?) {
        if (uri == null) return
        target = uri
        _state.update { it.copy(asking = PassphraseMode.RESTORE, outcome = null) }
    }

    fun cancelPassphrase() {
        val mode = _state.value.asking
        _state.update { it.copy(asking = null) }
        // The picker already created an empty file; don't leave it behind.
        if (mode == PassphraseMode.CREATE) target?.let { deleteQuietly(it) }
        target = null
    }

    /** Takes ownership of [passphrase] and wipes it when done. */
    fun submitPassphrase(passphrase: CharArray) {
        val uri = target ?: return
        val mode = _state.value.asking ?: return
        _state.update { it.copy(asking = null, busy = true) }
        viewModelScope.launch {
            try {
                when (mode) {
                    PassphraseMode.CREATE -> {
                        val ok = withContext(Dispatchers.Default) {
                            runCatching {
                                app.contentResolver.openOutputStream(uri, "wt")?.use { manager.create(passphrase, it) }
                                    ?: throw IOException("Cannot open file")
                            }.isSuccess
                        }
                        if (!ok) deleteQuietly(uri)
                        _state.update {
                            it.copy(busy = false, outcome = if (ok) BackupOutcome.Created else BackupOutcome.Failed(null))
                        }
                    }
                    PassphraseMode.RESTORE -> {
                        val result = withContext(Dispatchers.Default) {
                            runCatching {
                                app.contentResolver.openInputStream(uri)?.use { manager.read(it, passphrase) }
                                    ?: throw IOException("Cannot open file")
                            }
                        }
                        result.fold(
                            onSuccess = { preview -> _state.update { it.copy(busy = false, preview = preview) } },
                            onFailure = { e ->
                                _state.update {
                                    it.copy(busy = false, outcome = BackupOutcome.Failed((e as? BackupException)?.reason))
                                }
                            },
                        )
                    }
                }
            } finally {
                passphrase.fill('\u0000')
                target = null
            }
        }
    }

    fun confirmRestore() {
        val preview = _state.value.preview ?: return
        _state.update { it.copy(preview = null, busy = true) }
        viewModelScope.launch {
            val ok = runCatching { withContext(Dispatchers.IO) { manager.restore(preview) } }.isSuccess
            if (ok) onRestored(preview.payload.settings)
            _state.update {
                it.copy(
                    busy = false,
                    outcome = if (ok) BackupOutcome.Restored(preview.entryCount) else BackupOutcome.Failed(null),
                )
            }
        }
    }

    fun cancelRestore() = _state.update { it.copy(preview = null) }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }

    private fun deleteQuietly(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
    }

    companion object {
        fun factory(
            app: Application,
            manager: BackupManager,
            onRestored: (AppSettings) -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { BackupViewModel(app, manager, onRestored) }
        }
    }
}
