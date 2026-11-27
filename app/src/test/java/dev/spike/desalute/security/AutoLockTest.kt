package dev.spike.desalute.security

import org.junit.Assert.assertEquals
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

    @Test
    fun allowanceExtendsOnlyTheNextAbsence() {
        val a = AutoLock({ 0 })
        a.allowNextAbsence(300_000)
        a.onBackground(0)
        assertEquals(300_000, a.delayMs)
        assertFalse(a.onForeground(299_999))
        a.onBackground(400_000)
        assertTrue(a.onForeground(400_000))
    }

    @Test
    fun allowanceNeverShortensALongerSetting() {
        val a = AutoLock({ 600_000 })
        a.allowNextAbsence(300_000)
        a.onBackground(0)
        assertFalse(a.onForeground(599_999))
    }

    @Test
    fun timeoutChangesApplyToTheNextAbsence() {
        var t = 0L
        val a = AutoLock({ t })
        t = 60_000
        a.onBackground(0)
        assertFalse(a.onForeground(59_000))
    }
}
