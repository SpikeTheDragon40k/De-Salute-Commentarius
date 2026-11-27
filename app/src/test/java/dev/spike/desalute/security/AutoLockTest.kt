package dev.spike.desalute.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLockTest {
    @Test
    fun locksAfterTimeout() {
        val a = AutoLock({ 60_000 })
        a.onBackground(1_000)
        assertTrue(a.onForeground(61_000))
    }

    @Test
    fun staysUnlockedBeforeTimeout() {
        val a = AutoLock({ 60_000 })
        a.onBackground(1_000)
        assertFalse(a.onForeground(60_999))
    }

    @Test
    fun zeroTimeoutLocksImmediately() {
        val a = AutoLock({ 0 })
        a.onBackground(5)
        assertTrue(a.onForeground(5))
    }

    @Test
    fun foregroundWithoutBackgroundDoesNotLock() {
        assertFalse(AutoLock({ 0 }).onForeground(100))
    }

    @Test
    fun eachBackgroundCountsOnce() {
        val a = AutoLock({ 10 })
        a.onBackground(0)
        assertTrue(a.onForeground(20))
        assertFalse(a.onForeground(40))
    }
}
