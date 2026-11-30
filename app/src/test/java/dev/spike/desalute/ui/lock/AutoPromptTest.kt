package dev.spike.desalute.ui.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPromptTest {
    @Test
    fun promptsOnceWhenTheLockScreenFirstAppears() {
        val a = AutoPrompt()
        a.onStart()
        assertTrue(a.take(10_000))
        assertFalse(a.take(10_001)) // a second resume without a new start does nothing
    }

    @Test
    fun cancellingThePinScreenDoesNotLoop() {
        val a = AutoPrompt()
        a.onStart()
        assertTrue(a.take(10_000))
        a.promptStarted()
        a.onStart() // the PIN screen stopped and restarted the activity while the prompt was open
        a.promptEnded(12_000) // user cancelled
        a.onStart() // or the restart is delivered after the result
        assertFalse(a.take(12_500))
    }

    @Test
    fun promptsAgainWhenTheUserReallyComesBack() {
        val a = AutoPrompt()
        a.onStart()
        a.take(10_000)
        a.promptStarted()
        a.promptEnded(11_000)
        a.onStart() // later: the user opens the app again
        assertTrue(a.take(60_000))
    }

    @Test
    fun neverWhileAPromptIsOpen() {
        val a = AutoPrompt()
        a.promptStarted()
        a.onStart()
        assertFalse(a.take(99_999))
    }
}
