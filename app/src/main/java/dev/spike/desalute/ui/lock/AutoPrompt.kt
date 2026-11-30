package dev.spike.desalute.ui.lock

/**
 * When the lock screen should open the fingerprint/PIN prompt by itself: once each time the app
 * comes to the foreground, but not right after a prompt closed (cancelling the PIN screen briefly
 * stops and restarts the activity, which must not re-open the prompt in a loop).
 */
class AutoPrompt(private val quietAfterPromptMs: Long = 2_000) {
    private var armed = true
    private var inFlight = false
    private var lastEndedAt = Long.MIN_VALUE / 2

    /** The app came to the foreground (activity started). */
    fun onStart() {
        if (!inFlight) armed = true
    }

    /** @return true if the prompt should open now; consumes the arming either way. */
    fun take(nowMs: Long): Boolean {
        val go = armed && !inFlight && nowMs - lastEndedAt >= quietAfterPromptMs
        armed = false
        return go
    }

    fun promptStarted() {
        inFlight = true
    }

    fun promptEnded(nowMs: Long) {
        inFlight = false
        lastEndedAt = nowMs
    }
}
