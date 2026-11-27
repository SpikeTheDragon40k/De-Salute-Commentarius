package dev.spike.desalute.security

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LockManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val keyStore = FakeKeyStore()
    private val dbFiles = FakeDatabaseFiles()
    private var deviceSecure = true
    private var failOpen = false
    private val openedKeys = mutableListOf<ByteArray>()
    private val sessions = mutableListOf<FakeSession>()
    private val keyFile by lazy { File(tmp.root, "key.bin") }

    private fun manager() = LockManager(
        keyProvider = DbKeyProvider(keyStore, WrappedKeyFile(keyFile)),
        databaseFiles = dbFiles,
        isDeviceSecure = { deviceSecure },
        openSession = { key ->
            openedKeys += key
            if (failOpen) error("file is not a database")
            dbFiles.present = true
            FakeSession().also(sessions::add)
        },
    )

    private fun LockManager.setUpNow() = completeSetup(prepareSetup()!!)

    private fun LockManager.unlockNow() = completeUnlock(prepareUnlock()!!)

    @Test
    fun freshInstallNeedsSetup() {
        assertEquals(LockState.NeedsSetup, manager().state.value)
    }

    @Test
    fun freshInstallWithoutScreenLockIsRefused() {
        deviceSecure = false
        val m = manager()
        assertEquals(LockState.NoDeviceLock, m.state.value)
        assertNull(m.prepareSetup())
    }

    @Test
    fun settingAScreenLockAllowsSetupAfterRefresh() {
        deviceSecure = false
        val m = manager()
        deviceSecure = true
        m.refresh()
        assertEquals(LockState.NeedsSetup, m.state.value)
    }

    @Test
    fun setupUnlocksAndCreatesDatabase() {
        val m = manager()
        m.setUpNow()
        assertTrue(m.state.value is LockState.Unlocked)
        assertTrue(dbFiles.present)
    }

    @Test
    fun keyPassedToDatabaseIsWipedAfterOpening() {
        val m = manager()
        m.setUpNow()
        m.lock()
        m.unlockNow()
        assertEquals(2, openedKeys.size)
        openedKeys.forEach { key -> assertTrue(key.all { it == 0.toByte() }) }
    }

    @Test
    fun lockClosesSessionAndUnlockReopens() {
        val m = manager()
        m.setUpNow()
        m.lock()
        assertEquals(LockState.Locked, m.state.value)
        assertTrue(sessions.single().closed)
        m.unlockNow()
        assertTrue(m.state.value is LockState.Unlocked)
    }

    @Test
    fun restartWithExistingDiaryStartsLocked() {
        manager().setUpNow()
        assertEquals(LockState.Locked, manager().state.value)
    }

    @Test
    fun cancelledSetupLeavesSetupAvailable() {
        val m = manager()
        m.prepareSetup() // user cancels the prompt: cipher never authorised
        assertEquals(LockState.NeedsSetup, manager().state.value)
    }

    @Test
    fun missingKeystoreKeyAtStartIsKeyLost() {
        manager().setUpNow()
        keyStore.delete()
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.MISSING), manager().state.value)
    }

    @Test
    fun databaseWithoutWrappedKeyIsKeyLost() {
        manager().setUpNow()
        keyFile.delete()
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.MISSING), manager().state.value)
    }

    @Test
    fun invalidatedKeyOnUnlockIsKeyLost() {
        manager().setUpNow()
        keyStore.invalidated = true
        val m = manager()
        assertNull(m.prepareUnlock())
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.INVALIDATED), m.state.value)
    }

    @Test
    fun refreshKeepsKeyLost() {
        manager().setUpNow()
        keyStore.invalidated = true
        val m = manager()
        m.prepareUnlock()
        m.refresh()
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.INVALIDATED), m.state.value)
    }

    @Test
    fun refreshKeepsDiaryOpen() {
        val m = manager()
        m.setUpNow()
        m.refresh()
        assertTrue(m.state.value is LockState.Unlocked)
    }

    @Test
    fun tamperedKeyFileIsKeyLost() {
        manager().setUpNow()
        val bytes = keyFile.readBytes()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        keyFile.writeBytes(bytes)
        val m = manager()
        m.unlockNow()
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.CORRUPT), m.state.value)
    }

    @Test
    fun databaseThatWillNotOpenIsKeyLostAndKeyStillWiped() {
        manager().setUpNow()
        failOpen = true
        val m = manager()
        m.unlockNow()
        assertEquals(LockState.KeyLost(KeyUnavailableException.Reason.CORRUPT), m.state.value)
        assertTrue(openedKeys.last().all { it == 0.toByte() })
    }

    @Test
    fun startOverDeletesEverythingAndReturnsToSetup() {
        manager().setUpNow()
        keyStore.invalidated = true
        val m = manager()
        m.prepareUnlock()
        m.startOver()
        assertEquals(LockState.NeedsSetup, m.state.value)
        assertFalse(dbFiles.present)
        assertFalse(keyFile.exists())
        assertFalse(keyStore.exists())
    }

    @Test(expected = IllegalStateException::class)
    fun startOverIsRefusedWhileDiaryIsReadable() {
        val m = manager()
        m.setUpNow()
        m.lock()
        m.startOver()
    }

    @Test
    fun unlockIsIgnoredWhenNotLocked() {
        val m = manager()
        assertNull(m.prepareUnlock())
        assertEquals(LockState.NeedsSetup, m.state.value)
    }
}
