package dev.spike.desalute.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class VersionTapCounterTest {
    private fun tapN(c: VersionTapCounter, n: Int, start: Long = 0, gap: Long = 300) =
        (0 until n).map { c.tap(start + it * gap, alreadyUnlocked = false) }

    @Test
    fun countdownFromTenthTapThenUnlock() {
        val results = tapN(VersionTapCounter(), 15)
        assertEquals(List(9) { VersionTapCounter.Result.Nothing }, results.take(9))
        assertEquals((5 downTo 1).map { VersionTapCounter.Result.Countdown(it) }, results.subList(9, 14))
        assertEquals(VersionTapCounter.Result.Unlocked, results.last())
    }

    @Test
    fun pauseOverTwoSecondsResets() {
        val c = VersionTapCounter()
        tapN(c, 12)
        // 2.1 s after the 12th tap: counting starts over from 1.
        assertEquals(VersionTapCounter.Result.Nothing, c.tap(11 * 300L + 2_100, alreadyUnlocked = false))
        val more = (1..14).map { c.tap(11 * 300L + 2_100 + it * 300L, alreadyUnlocked = false) }
        assertEquals(VersionTapCounter.Result.Countdown(1), more[12])
        assertEquals(VersionTapCounter.Result.Unlocked, more.last())
    }

    @Test
    fun exactlyTwoSecondsDoesNotReset() {
        val c = VersionTapCounter()
        tapN(c, 9)
        assertEquals(VersionTapCounter.Result.Countdown(5), c.tap(8 * 300L + 2_000, alreadyUnlocked = false))
    }

    @Test
    fun alreadyUnlockedDoesNothing() {
        val c = VersionTapCounter()
        repeat(20) { assertEquals(VersionTapCounter.Result.Nothing, c.tap(it * 100L, alreadyUnlocked = true)) }
    }
}
