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
) {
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

    /** @return the cipher to authorise, or null if setup cannot start. */
    @Synchronized
    fun prepareSetup(): Cipher? {
        if (_state.value != LockState.NeedsSetup) return null
        if (!isDeviceSecure()) {
            _state.value = LockState.NoDeviceLock
            return null
        }
        return keyProvider.prepareSetup()
    }

    @Synchronized
    fun completeSetup(authorisedCipher: Cipher) {
        check(_state.value == LockState.NeedsSetup) { "Not in setup" }
        open { keyProvider.completeSetup(authorisedCipher) }
    }

    /** @return the cipher to authorise, or null if the key is gone (state becomes [LockState.KeyLost]). */
    @Synchronized
    fun prepareUnlock(): Cipher? {
        if (_state.value != LockState.Locked) return null
        return try {
            keyProvider.prepareUnlock()
        } catch (e: KeyUnavailableException) {
            _state.value = LockState.KeyLost(e.reason)
            null
        }
    }

    @Synchronized
    fun completeUnlock(authorisedCipher: Cipher) {
        if (_state.value != LockState.Locked) return
        open { keyProvider.completeUnlock(authorisedCipher) }
    }

    private inline fun open(rawKey: () -> ByteArray) {
        var key: ByteArray? = null
        try {
            key = rawKey()
            _state.value = LockState.Unlocked(openSession(key))
        } catch (e: KeyUnavailableException) {
            _state.value = LockState.KeyLost(e.reason)
        } catch (_: Exception) {
            // SQLCipher could not open the database with this key: it is damaged or not ours.
            _state.value = LockState.KeyLost(KeyUnavailableException.Reason.CORRUPT)
        } finally {
            key?.fill(0)
        }
    }

    @Synchronized
    fun lock() {
        val current = _state.value
        if (current is LockState.Unlocked) {
            _state.value = LockState.Locked
            current.session.close()
        }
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
