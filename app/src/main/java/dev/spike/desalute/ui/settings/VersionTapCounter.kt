package dev.spike.desalute.ui.settings

/** Counts taps on the app version; a pause longer than [resetAfterMs] starts over. */
class VersionTapCounter(
    private val needed: Int = 15,
    private val countdownFrom: Int = 10,
    private val resetAfterMs: Long = 2_000,
) {
    sealed interface Result {
        data object Nothing : Result
        data class Countdown(val remaining: Int) : Result
        data object Unlocked : Result
    }

    private var count = 0
    private var lastTap = Long.MIN_VALUE

    fun tap(nowMs: Long, alreadyUnlocked: Boolean): Result {
        if (alreadyUnlocked) return Result.Nothing
        count = if (lastTap != Long.MIN_VALUE && nowMs - lastTap > resetAfterMs) 1 else count + 1
        lastTap = nowMs
        return when {
            count >= needed -> {
                count = 0
                Result.Unlocked
            }
            count >= countdownFrom -> Result.Countdown(needed - count)
            else -> Result.Nothing
        }
    }
}
