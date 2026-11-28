package dev.spike.desalute.security

sealed interface LockState {
    /** First run on a phone without a screen lock: setup is refused until one is set. */
    data object NoDeviceLock : LockState

    /** First run: no key and no database yet. */
    data object NeedsSetup : LockState

    data object Locked : LockState

    data class Unlocked(val session: Session) : LockState

    /** A database exists but can never be opened again. */
    data class KeyLost(val reason: KeyUnavailableException.Reason) : LockState

    /**
     * The key worked but the database could not be opened for another reason (an app or device
     * problem, not a lost key). Nothing is deleted; the user can try again or report [detail].
     */
    data class OpenFailed(val detail: String) : LockState
}
