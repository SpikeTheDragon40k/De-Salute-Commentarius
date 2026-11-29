package dev.spike.desalute.security

import javax.crypto.Cipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the lock state and the open database. Authentication itself happens in the UI:
 * `prepare*` returns a cipher for BiometricPrompt, `complete*` takes the authorised cipher.
 * `complete*` and [startOver] do disk work and must run off the main thread.
 */
class LockManager(
    private val keyProvider: DbKeyProvider,
    private val databaseFiles: DatabaseFiles,
    private val isDeviceSecure: () -> Boolean,
    private val openSession: (rawKey: ByteArray) -> Session,
    /** True when [openSession] failed because the key does not match the database. */
    private val isWrongKey: (Throwable) -> Boolean,
) {
    /** Outcome of a `prepare*` call. */
    sealed interface Prepared {
        data class Ready(val cipher: Cipher) : Prepared

        /** Nothing to do now; the state says why (setup refused, key lost, not locked). */
        data object NotNow : Prepared

        /** Unexpected failure (e.g. a Keystore error on this device); the state is unchanged. */
        data class Failed(val detail: String) : Prepared
    }

    private val _state = MutableStateFlow(evaluate())
    val state: StateFlow<LockState> = _state.asStateFlow()

    /**
     * Re-checks the device and key state, e.g. after returning from system settings.
     * An open diary stays open and a lost key stays lost.
     */
    @Synchronized
    fun refresh() {
        val current = _state.value
        if (current is LockState.Unlocked || current is LockState.KeyLost) return
        _state.value = evaluate()
    }

    private fun evaluate(): LockState {
        val hasWrapped = keyProvider.hasWrappedKey()
        val hasDb = databaseFiles.exists()
        return when {
            !hasWrapped && !hasDb -> if (isDeviceSecure()) LockState.NeedsSetup else LockState.NoDeviceLock
            hasWrapped && keyProvider.keyExists() -> LockState.Locked
            else -> LockState.KeyLost(KeyUnavailableException.Reason.MISSING)
        }
    }

    @Synchronized
    fun prepareSetup(): Prepared {
        if (_state.value != LockState.NeedsSetup) return Prepared.NotNow
        if (!isDeviceSecure()) {
            _state.value = LockState.NoDeviceLock
            return Prepared.NotNow
        }
        return try {
            Prepared.Ready(keyProvider.prepareSetup())
        } catch (e: Exception) {
            Prepared.Failed(e.technicalDetail())
        }
    }

    @Synchronized
    fun completeSetup(authorisedCipher: Cipher) {
        check(_state.value == LockState.NeedsSetup) { "Not in setup" }
        open { keyProvider.completeSetup(authorisedCipher) }
    }

    /** A lost key moves the state to [LockState.KeyLost]; any other failure leaves it Locked. */
    @Synchronized
    fun prepareUnlock(): Prepared {
        if (_state.value != LockState.Locked) return Prepared.NotNow
        return try {
            Prepared.Ready(keyProvider.prepareUnlock())
        } catch (e: KeyUnavailableException) {
            _state.value = LockState.KeyLost(e.reason)
            Prepared.NotNow
        } catch (e: Exception) {
            Prepared.Failed(e.technicalDetail())
        }
    }

    /**
     * Passphrase kept after unlocking with the version 1 key, only until [completeKeyUpgrade] or
     * [abandonKeyUpgrade] (or [lock]) wipes it.
     */
    private var pendingUpgrade: ByteArray? = null

    @Synchronized
    fun completeUnlock(authorisedCipher: Cipher) {
        if (_state.value != LockState.Locked) return
        val legacy = keyProvider.usesLegacyKey()
        var passphrase: ByteArray? = null
        open {
            passphrase = keyProvider.unwrapPassphrase(authorisedCipher)
            DbKeyProvider.toSqlCipherRawKey(passphrase!!)
        }
        if (legacy && _state.value is LockState.Unlocked) {
            pendingUpgrade = passphrase
        } else {
            passphrase?.fill(0)
        }
    }

    /** True right after an unlock with the version 1 key: the app should replace it now. */
    val hasPendingKeyUpgrade: Boolean @Synchronized get() = pendingUpgrade != null

    /** True while the stored passphrase is wrapped by the version 1 key. */
    fun usesLegacyKey(): Boolean = keyProvider.usesLegacyKey()

    @Synchronized
    fun prepareKeyUpgrade(): Prepared {
        if (pendingUpgrade == null || _state.value !is LockState.Unlocked) return Prepared.NotNow
        return try {
            Prepared.Ready(keyProvider.prepareUpgrade())
        } catch (e: Exception) {
            abandonKeyUpgrade()
            Prepared.Failed(e.technicalDetail())
        }
    }

    /** @return true if the passphrase is now wrapped by the current key. */
    @Synchronized
    fun completeKeyUpgrade(authorisedCipher: Cipher): Boolean {
        val passphrase = pendingUpgrade ?: return false
        return try {
            keyProvider.completeUpgrade(authorisedCipher, passphrase)
            true
        } catch (_: Exception) {
            false // The old wrapping is untouched; the upgrade is offered again next unlock.
        } finally {
            abandonKeyUpgrade()
        }
    }

    @Synchronized
    fun abandonKeyUpgrade() {
        pendingUpgrade?.fill(0)
        pendingUpgrade = null
    }

    private inline fun open(rawKey: () -> ByteArray) {
        var key: ByteArray? = null
        try {
            key = rawKey()
            _state.value = LockState.Unlocked(openSession(key))
        } catch (e: KeyUnavailableException) {
            _state.value = LockState.KeyLost(e.reason)
        } catch (t: Throwable) {
            // Only a key that does not match the database means it is lost. Anything else (a
            // failed migration, a missing native library) must never lead to "start over".
            _state.value = if (isWrongKey(t)) {
                LockState.KeyLost(KeyUnavailableException.Reason.CORRUPT)
            } else {
                LockState.OpenFailed(t.technicalDetail())
            }
        } finally {
            key?.fill(0)
        }
    }

    @Synchronized
    fun lock() {
        abandonKeyUpgrade()
        val current = _state.value
        if (current is LockState.Unlocked) {
            _state.value = LockState.Locked
            current.session.close()
        }
    }

    /** After [LockState.OpenFailed]: back to the lock screen to try again. Nothing is deleted. */
    @Synchronized
    fun retryAfterFailure() {
        if (_state.value is LockState.OpenFailed) _state.value = evaluate()
    }

    /** Permanently deletes the database and key. Only offered when the old diary is unreadable. */
    @Synchronized
    fun startOver() {
        check(_state.value is LockState.KeyLost) { "Only allowed when the key is lost" }
        databaseFiles.delete()
        keyProvider.destroy()
        _state.value = evaluate()
    }
}
