package dev.spike.desalute.security

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WrappedKeyFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file() = File(tmp.root, "key.bin")

    @Test
    fun roundTrip() {
        val f = WrappedKeyFile(file())
        f.write(WrappedKey(ByteArray(12) { it.toByte() }, ByteArray(48) { 7 }))
        val read = f.read()
        assertArrayEquals(ByteArray(12) { it.toByte() }, read.iv)
        assertArrayEquals(ByteArray(48) { 7 }, read.ciphertext)
    }

    @Test
    fun missingFileIsMissing() {
        val e = assertThrows(KeyUnavailableException::class.java) { WrappedKeyFile(file()).read() }
        assertEquals(KeyUnavailableException.Reason.MISSING, e.reason)
    }

    @Test
    fun wrongMagicIsCorrupt() {
        file().writeBytes("XXXX".toByteArray() + byteArrayOf(12) + ByteArray(60))
        val e = assertThrows(KeyUnavailableException::class.java) { WrappedKeyFile(file()).read() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun truncatedFileIsCorrupt() {
        val f = WrappedKeyFile(file())
        f.write(WrappedKey(ByteArray(12), ByteArray(48)))
        file().writeBytes(file().readBytes().copyOf(10))
        val e = assertThrows(KeyUnavailableException::class.java) { f.read() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun emptyFileIsCorrupt() {
        file().writeBytes(ByteArray(0))
        val e = assertThrows(KeyUnavailableException::class.java) { WrappedKeyFile(file()).read() }
        assertEquals(KeyUnavailableException.Reason.CORRUPT, e.reason)
    }

    @Test
    fun deleteRemovesFile() {
        val f = WrappedKeyFile(file())
        f.write(WrappedKey(ByteArray(12), ByteArray(48)))
        f.delete()
        assertFalse(f.exists())
    }

    @Test
    fun currentKeyFilesUseDsk2AndLegacyFilesReadAsVersion1() {
        val f = WrappedKeyFile(file())
        f.write(WrappedKey(ByteArray(12), ByteArray(48)))
        assertArrayEquals("DSK2".toByteArray(), file().readBytes().copyOf(4))
        assertEquals(WrappedKey.CURRENT_KEY_VERSION, f.read().keyVersion)
        // Exactly what 1.0/1.1.0 wrote.
        file().writeBytes("DSK1".toByteArray() + byteArrayOf(12) + ByteArray(12) + ByteArray(48))
        assertEquals(WrappedKey.LEGACY_KEY_VERSION, f.read().keyVersion)
    }
}
