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
    private var openFailure: Throwable? = null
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
            openFailure?.let { throw it }
            dbFiles.present = true
            FakeSession().also(sessions::add)
        },
        isWrongKey = { it.message?.contains("file is not a database") == true },
    )

    private fun LockManager.setUpNow() = completeSetup((prepareSetup() as LockManager.Prepared.Ready).cipher)

    private fun LockManager.unlockNow() = completeUnlock((prepareUnlock() as LockManager.Prepared.Ready).cipher)

    @Test
    fun freshInstallNeedsSetup() {
        assertEquals(LockState.NeedsSetup, manager().state.value)
    }

    @Test
    fun freshInstallWithoutScreenLockIsRefused() {
        deviceSecure = false
        val m = manager()
        assertEquals(LockState.NoDeviceLock, m.state.value)
        assertEquals(LockManager.Prepared.NotNow, m.prepareSetup())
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
        assertEquals(LockManager.Prepared.NotNow, m.prepareUnlock())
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
        assertEquals(LockManager.Prepared.NotNow, m.prepareUnlock())
        assertEquals(LockState.NeedsSetup, m.state.value)
    }

    @Test
    fun keystoreErrorOnUnlockIsReportedNotThrownAndKeepsTheDiary() {
        manager().setUpNow()
        keyStore.failWith = java.security.ProviderException("Keystore operation failed")
        val m = manager()
        val p = m.prepareUnlock()
        assertTrue(p is LockManager.Prepared.Failed)
        assertTrue((p as LockManager.Prepared.Failed).detail.contains("ProviderException: Keystore operation failed"))
        assertEquals(LockState.Locked, m.state.value)
        keyStore.failWith = null
        m.unlockNow()
        assertTrue(m.state.value is LockState.Unlocked)
    }

    @Test
    fun keystoreErrorOnSetupIsReportedNotThrown() {
        keyStore.failWith = IllegalStateException("no StrongBox today")
        val m = manager()
        assertTrue(m.prepareSetup() is LockManager.Prepared.Failed)
        assertEquals(LockState.NeedsSetup, m.state.value)
    }

    @Test
    fun otherDatabaseErrorsNeverOfferToDeleteTheDiary() {
        manager().setUpNow()
        for (failure in listOf(IllegalStateException("A migration from 2 to 3 was required"), UnsatisfiedLinkError("libsqlcipher.so"))) {
            openFailure = failure
            val m = manager()
            m.unlockNow()
            val state = m.state.value
            assertTrue("$failure -> $state", state is LockState.OpenFailed)
            assertTrue(dbFiles.present)
            assertTrue(keyFile.exists())
            // Start over is refused: only a lost key allows it.
            assertTrue(runCatching { m.startOver() }.isFailure)
            openFailure = null
            m.retryAfterFailure()
            assertEquals(LockState.Locked, m.state.value)
            m.unlockNow()
            assertTrue(m.state.value is LockState.Unlocked)
            m.lock()
        }
    }

    @Test
    fun technicalDetailNamesTheExceptionChain() {
        val e = RuntimeException("outer", java.security.InvalidKeyException("inner"))
        assertEquals("RuntimeException: outer ← InvalidKeyException: inner", e.technicalDetail())
    }

    private val legacyStore = FakeKeyStore()

    private fun upgradableManager() = LockManager(
        keyProvider = DbKeyProvider(keyStore, WrappedKeyFile(keyFile), legacyKeyStore = legacyStore),
        databaseFiles = dbFiles,
        isDeviceSecure = { deviceSecure },
        openSession = { key ->
            openedKeys += key.copyOf()
            dbFiles.present = true
            FakeSession().also(sessions::add)
        },
        isWrongKey = { false },
    )

    private fun legacyInstall() {
        legacyStore.create()
        val c = legacyStore.encryptCipher()
        WrappedKeyFile(keyFile).write(WrappedKey(c.iv, c.doFinal(ByteArray(32) { 3 }), WrappedKey.LEGACY_KEY_VERSION))
        dbFiles.present = true
    }

    @Test
    fun unlockWithLegacyKeyOffersUpgradeAndKeepsTheSameDatabaseKey() {
        legacyInstall()
        val m = upgradableManager()
        assertEquals(LockState.Locked, m.state.value)
        m.unlockNow()
        assertTrue(m.state.value is LockState.Unlocked)
        assertTrue(m.hasPendingKeyUpgrade)
        assertTrue(m.completeKeyUpgrade((m.prepareKeyUpgrade() as LockManager.Prepared.Ready).cipher))
        assertFalse(m.hasPendingKeyUpgrade)
        assertFalse(m.usesLegacyKey())
        assertFalse(legacyStore.exists())
        // Next start: unlocks with the current key, same database key, nothing more to upgrade.
        val again = upgradableManager()
        again.unlockNow()
        assertFalse(again.hasPendingKeyUpgrade)
        assertTrue(openedKeys[0].contentEquals(openedKeys[1]))
    }

    @Test
    fun currentKeyNeverOffersUpgrade() {
        val m = upgradableManager()
        m.setUpNow()
        m.lock()
        m.unlockNow()
        assertFalse(m.hasPendingKeyUpgrade)
        assertEquals(LockManager.Prepared.NotNow, m.prepareKeyUpgrade())
    }

    @Test
    fun abandonedOrLockedUpgradeWipesThePassphraseAndRetriesNextTime() {
        legacyInstall()
        val m = upgradableManager()
        m.unlockNow()
        m.lock() // e.g. auto-lock while the second prompt is open
        assertFalse(m.hasPendingKeyUpgrade)
        assertTrue(m.usesLegacyKey())
        m.unlockNow()
        assertTrue(m.hasPendingKeyUpgrade)
        m.abandonKeyUpgrade()
        assertFalse(m.hasPendingKeyUpgrade)
        assertTrue(m.usesLegacyKey())
    }
}
