package dev.spike.desalute.security

/** Decides whether to lock when the app comes back, given how long it spent in the background. */
class AutoLock(private val timeoutMs: () -> Long) {
    private var backgroundedAt: Long? = null
    private var allowance = 0L
    private var currentTimeout = 0L

    /** Timeout for the background period in progress. */
    val delayMs: Long get() = currentTimeout

    /**
     * The next trip to the background is one the app started itself (share sheet, file picker),
     * so it may last at least [minMs] before the diary locks, whatever the setting.
     */
    fun allowNextAbsence(minMs: Long) {
        allowance = minMs
    }

    fun onBackground(nowMs: Long) {
        backgroundedAt = nowMs
        currentTimeout = maxOf(timeoutMs(), allowance)
        allowance = 0
    }

    /** Returns true if the timeout passed while in the background. */
    fun onForeground(nowMs: Long): Boolean {
        val since = backgroundedAt ?: return false
        backgroundedAt = null
        return nowMs - since >= currentTimeout
    }

    companion object {
        /** How long the share sheet or a file picker may keep the diary open in the background. */
        const val OWN_ACTIVITY_ALLOWANCE_MS = 5 * 60_000L
    }
}
