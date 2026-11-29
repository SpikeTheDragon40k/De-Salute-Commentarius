package dev.spike.desalute.security

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DbKeyProviderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val keyStore = FakeKeyStore()
    private val keyFile by lazy { File(tmp.root, "key.bin") }
    private val provider by lazy { DbKeyProvider(keyStore, WrappedKeyFile(keyFile)) }

    private fun setUp(): ByteArray = provider.completeSetup(provider.prepareSetup())

    private fun unlock(): ByteArray = provider.completeUnlock(provider.prepareUnlock())

    @Test
    fun unlockReturnsSameKeyAsSetup() {
        val created = setUp()
        assertArrayEquals(created, unlock())
    }

    @Test
    fun rawKeyHasSqlCipherFormat() {
        val raw = String(setUp(), Charsets.US_ASCII)
        assertTrue(raw, Regex("x'[0-9a-f]{64}'").matches(raw))
    }

    @Test
    fun eachSetupCreatesADifferentKey() {
        val first = setUp()
        val second = setUp()
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun wrappedFileDoesNotContainThePassphrase() {
        val raw = String(setUp(), Charsets.US_ASCII)
        val hex = raw.substring(2, raw.length - 1)
        val passphrase = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val stored = keyFile.readBytes()
        val found = (0..stored.size - passphrase.size).any {
            stored.copyOfRange(it, it + passphrase.size).contentEquals(passphrase)
        }
        assertFalse(found)
    }

    @Test
    fun missingKeystoreKey() {
        setUp()
        keyStore.delete()
        val e = assertThrows(KeyUnavailableException::class.java) { provider.prepareUnlock() }
        assertEquals(KeyUnavailableException.Reason.MISSING, e.reason)
    }

    @Test
    fun invalidatedKeystoreKey() {
        setUp()
        keyStore.invalidated = true
        val e = assertThrows(KeyUnavailableException::class.java) { provider.prepareUnlock() }
        assertEquals(KeyUnavailableException.Reason.INVALIDATED, e.reason)
    }

    @Test
    fun missingWrappedKeyFile() {
        setUp()
        keyFile.delete()
        val e = assertThrows(KeyUnavailableException::class.java) { provider.prepareUnlock() }
        assertEquals(KeyUnavailableException.Reason.MISSING, e.reason)
    }

    @Test
    fun wrongKeyIsRejected() {
        setUp()
        keyStore.create() // a different key with the same alias, e.g. after a reset
        val e = assertThrows(KeyUnavailableException::class.java) { unlock() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun tamperedCiphertextIsRejected() {
        setUp()
        val bytes = keyFile.readBytes()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        keyFile.writeBytes(bytes)
        val e = assertThrows(KeyUnavailableException::class.java) { unlock() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun tamperedIvIsRejected() {
        setUp()
        val bytes = keyFile.readBytes()
        bytes[5] = (bytes[5].toInt() xor 0x01).toByte() // first IV byte, after "DSK1" + length
        keyFile.writeBytes(bytes)
        val e = assertThrows(KeyUnavailableException::class.java) { unlock() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun destroyRemovesKeyAndFile() {
        setUp()
        provider.destroy()
        assertFalse(provider.keyExists())
        assertFalse(provider.hasWrappedKey())
    }

    @Test
    fun rawKeyEncoding() {
        val raw = DbKeyProvider.toSqlCipherRawKey(byteArrayOf(0x00, 0x7f, 0x80.toByte(), 0xff.toByte()))
        assertEquals("x'007f80ff'", String(raw, Charsets.US_ASCII))
    }

    private val legacyStore = FakeKeyStore()
    private val upgradable by lazy { DbKeyProvider(keyStore, WrappedKeyFile(keyFile), legacyKeyStore = legacyStore) }

    /** Wraps a passphrase the way 1.0/1.1.0 did: legacy key, DSK1 file. */
    private fun legacyInstall(): ByteArray {
        val passphrase = ByteArray(32) { (it * 7).toByte() }
        legacyStore.create()
        val c = legacyStore.encryptCipher()
        WrappedKeyFile(keyFile).write(WrappedKey(c.iv, c.doFinal(passphrase), WrappedKey.LEGACY_KEY_VERSION))
        return passphrase
    }

    @Test
    fun legacyInstallStillUnlocks() {
        val passphrase = legacyInstall()
        assertTrue(upgradable.usesLegacyKey())
        assertTrue(upgradable.keyExists())
        assertFalse(keyStore.exists()) // the current key is not needed yet
        assertArrayEquals(passphrase, upgradable.unwrapPassphrase(upgradable.prepareUnlock()))
    }

    @Test
    fun upgradeRewrapsWithCurrentKeyAndDeletesLegacy() {
        val passphrase = legacyInstall()
        val before = upgradable.completeUnlock(upgradable.prepareUnlock())
        upgradable.completeUpgrade(upgradable.prepareUpgrade(), passphrase.copyOf())
        assertFalse(upgradable.usesLegacyKey())
        assertFalse(legacyStore.exists())
        assertTrue(keyStore.exists())
        assertArrayEquals(before, upgradable.completeUnlock(upgradable.prepareUnlock()))
    }

    @Test
    fun interruptedUpgradeKeepsTheOldWrappingWorking() {
        val passphrase = legacyInstall()
        upgradable.prepareUpgrade() // user cancels the second prompt
        assertTrue(upgradable.usesLegacyKey())
        assertArrayEquals(passphrase, upgradable.unwrapPassphrase(upgradable.prepareUnlock()))
    }

    @Test
    fun legacyFileWithoutLegacyKeyIsMissing() {
        legacyInstall()
        legacyStore.delete()
        assertFalse(upgradable.keyExists())
        val e = assertThrows(KeyUnavailableException::class.java) { upgradable.prepareUnlock() }
        assertEquals(KeyUnavailableException.Reason.MISSING, e.reason)
    }

    @Test
    fun setupAndDestroyRemoveTheLegacyKey() {
        legacyInstall()
        upgradable.completeSetup(upgradable.prepareSetup())
        assertFalse(legacyStore.exists())
        assertFalse(upgradable.usesLegacyKey())
        legacyStore.create()
        upgradable.destroy()
        assertFalse(legacyStore.exists())
        assertFalse(keyStore.exists())
    }
}
