package dev.spike.desalute.security

/** Decides whether to lock when the app comes back, given how long it spent in the background. */
class AutoLock(private val timeoutMs: () -> Long) {
    private var backgroundedAt: Long? = null

    val delayMs: Long get() = timeoutMs()

    fun onBackground(nowMs: Long) {
        backgroundedAt = nowMs
    }

    /** Returns true if the timeout passed while in the background. */
    fun onForeground(nowMs: Long): Boolean {
        val since = backgroundedAt ?: return false
        backgroundedAt = null
        return nowMs - since >= timeoutMs()
    }
}
