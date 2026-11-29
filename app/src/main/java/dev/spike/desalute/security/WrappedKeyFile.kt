package dev.spike.desalute.security

import java.io.File
import java.io.IOException

/** IV and ciphertext of the wrapped database passphrase, and which key version wrapped it. */
class WrappedKey(val iv: ByteArray, val ciphertext: ByteArray, val keyVersion: Int = CURRENT_KEY_VERSION) {
    companion object {
        /** Version 1: legacy Keystore key with unlocked-device-required. */
        const val LEGACY_KEY_VERSION = 1
        const val CURRENT_KEY_VERSION = 2
    }
}

/**
 * Stores the wrapped passphrase in app-private, never-backed-up storage.
 *
 * Format: magic `DSK1` (legacy key) or `DSK2` (current key) · IV length (1 byte) · IV ·
 * ciphertext (including the GCM tag). Writes are atomic (temporary file, then rename).
 */
class WrappedKeyFile(private val file: File) {

    fun exists(): Boolean = file.exists()

    fun write(key: WrappedKey) {
        require(key.iv.size in 1..255) { "Bad IV length" }
        val magic = magics[key.keyVersion] ?: throw IllegalArgumentException("Unknown key version")
        val bytes = magic + byteArrayOf(key.iv.size.toByte()) + key.iv + key.ciphertext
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
        val headerSize = MAGIC_BYTES + 1
        if (bytes.size < headerSize) throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        val head = bytes.copyOfRange(0, MAGIC_BYTES)
        val version = magics.entries.firstOrNull { it.value.contentEquals(head) }?.key
            ?: throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        val ivLength = bytes[MAGIC_BYTES].toInt() and 0xFF
        val ciphertextStart = headerSize + ivLength
        if (ivLength == 0 || bytes.size <= ciphertextStart) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        }
        return WrappedKey(
            iv = bytes.copyOfRange(headerSize, ciphertextStart),
            ciphertext = bytes.copyOfRange(ciphertextStart, bytes.size),
            keyVersion = version,
        )
    }

    fun delete() {
        file.delete()
        File(file.path + ".tmp").delete()
    }

    private companion object {
        const val MAGIC_BYTES = 4
        val magics = mapOf(
            WrappedKey.LEGACY_KEY_VERSION to "DSK1".toByteArray(Charsets.US_ASCII),
            WrappedKey.CURRENT_KEY_VERSION to "DSK2".toByteArray(Charsets.US_ASCII),
        )
    }
}
