package dev.spike.desalute.security

import java.io.File
import java.io.IOException

/** IV and ciphertext of the wrapped database passphrase. */
class WrappedKey(val iv: ByteArray, val ciphertext: ByteArray)

/**
 * Stores the wrapped passphrase in app-private, never-backed-up storage.
 *
 * Format: magic `DSK1` · IV length (1 byte) · IV · ciphertext (including the GCM tag).
 */
class WrappedKeyFile(private val file: File) {

    fun exists(): Boolean = file.exists()

    fun write(key: WrappedKey) {
        require(key.iv.size in 1..255) { "Bad IV length" }
        val bytes = MAGIC + byteArrayOf(key.iv.size.toByte()) + key.iv + key.ciphertext
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("Could not save wrapped key")
        }
    }

    /** @throws KeyUnavailableException if the file is missing or malformed. */
    fun read(): WrappedKey {
        if (!file.exists()) throw KeyUnavailableException(KeyUnavailableException.Reason.MISSING)
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT, e)
        }
        val headerSize = MAGIC.size + 1
        if (bytes.size < headerSize || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        }
        val ivLength = bytes[MAGIC.size].toInt() and 0xFF
        val ciphertextStart = headerSize + ivLength
        if (ivLength == 0 || bytes.size <= ciphertextStart) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        }
        return WrappedKey(
            iv = bytes.copyOfRange(headerSize, ciphertextStart),
            ciphertext = bytes.copyOfRange(ciphertextStart, bytes.size),
        )
    }

    fun delete() {
        file.delete()
        File(file.path + ".tmp").delete()
    }

    private companion object {
        val MAGIC = "DSK1".toByteArray(Charsets.US_ASCII)
    }
}
