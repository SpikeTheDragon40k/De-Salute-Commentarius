package dev.spike.desalute.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCryptoTest {
    private val pass = "correct horse battery".toCharArray()
    private val plain = "{\"hello\":\"diary\"}".toByteArray()

    // Fast settings for most tests; the real 600,000 iterations are covered once below.
    private fun enc(p: ByteArray = plain, iterations: Int = 1_000) = BackupCrypto.encrypt(p, pass, iterations)

    private fun dec(file: ByteArray, passphrase: CharArray = pass) = BackupCrypto.decrypt(file, passphrase, minIterations = 1_000)

    private fun reason(block: () -> Unit) = assertThrows(BackupException::class.java) { block() }.reason

    @Test
    fun roundTripWithRealIterationCount() {
        val file = BackupCrypto.encrypt(plain, pass)
        assertEquals(600_000, BackupFormat.parseHeader(file).iterations)
        assertArrayEquals(plain, BackupCrypto.decrypt(file, pass))
    }

    @Test
    fun headerLayout() {
        val file = enc()
        assertArrayEquals("DSC1".toByteArray(), file.copyOf(4))
        assertEquals(1, file[4].toInt())
        assertEquals(BackupFormat.HEADER_BYTES + plain.size + BackupFormat.TAG_BYTES, file.size)
    }

    @Test
    fun ciphertextDoesNotContainPlaintext() {
        assertFalse(String(enc(), Charsets.ISO_8859_1).contains("diary"))
    }

    @Test
    fun saltAndIvDifferEachTime() {
        val a = BackupFormat.parseHeader(enc(), 1_000)
        val b = BackupFormat.parseHeader(enc(), 1_000)
        assertFalse(a.salt.contentEquals(b.salt))
        assertFalse(a.iv.contentEquals(b.iv))
    }

    @Test
    fun wrongPassphrase() {
        assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(enc(), "wrong passphrase!".toCharArray()) })
    }

    @Test
    fun tamperedCiphertext() {
        val file = enc()
        file[file.size - 20] = (file[file.size - 20].toInt() xor 1).toByte()
        assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(file) })
    }

    @Test
    fun tamperedTag() {
        val file = enc()
        file[file.size - 1] = (file[file.size - 1].toInt() xor 1).toByte()
        assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(file) })
    }

    @Test
    fun tamperedSaltOrIvIsDetected() {
        for (offset in listOf(5, 5 + 16 + 4)) { // first salt byte, first IV byte
            val file = enc()
            file[offset] = (file[offset].toInt() xor 1).toByte()
            assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(file) })
        }
    }

    @Test
    fun loweredIterationCountIsRejected() {
        val file = BackupCrypto.encrypt(plain, pass)
        // Attacker lowers 600,000 to 1,000 to speed up guessing: refused before any decryption.
        file[21] = 0; file[22] = 0; file[23] = 0x03; file[24] = 0xE8.toByte()
        assertEquals(BackupException.Reason.DAMAGED, reason { BackupCrypto.decrypt(file, pass) })
    }

    @Test
    fun alteredIterationCountInRangeFailsAuthentication() {
        val file = enc(iterations = 1_000)
        file[24] = (file[24].toInt() + 1).toByte() // 1,001 iterations: header no longer matches
        assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(file) })
    }

    @Test
    fun truncatedFile() {
        val file = enc()
        assertEquals(BackupException.Reason.DAMAGED, reason { dec(file.copyOf(BackupFormat.HEADER_BYTES + 3)) })
        assertEquals(BackupException.Reason.AUTHENTICATION_FAILED, reason { dec(file.copyOf(file.size - 1)) })
    }

    @Test
    fun notABackup() {
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason { dec("%PDF-1.7 hello".toByteArray()) })
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason { dec(ByteArray(0)) })
    }

    @Test
    fun newerFormatVersion() {
        val file = enc()
        file[4] = 2
        assertEquals(BackupException.Reason.UNSUPPORTED_VERSION, reason { dec(file) })
    }

    @Test
    fun emptyPayloadRoundTrips() {
        assertArrayEquals(ByteArray(0), dec(enc(ByteArray(0))))
    }
}
