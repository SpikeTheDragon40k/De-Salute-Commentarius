package dev.spike.desalute.backup

import java.nio.ByteBuffer

/**
 * `.dsc` backup file layout, all integers big-endian:
 *
 * ```
 * "DSC1" (4) · format version (1) · salt (16) · PBKDF2 iterations (4) · IV (12) · AES-256-GCM ciphertext + 16-byte tag
 * ```
 *
 * The 37-byte header is authenticated as GCM associated data, so changing any of it (for example
 * lowering the iteration count) makes decryption fail.
 */
object BackupFormat {
    val MAGIC = byteArrayOf('D'.code.toByte(), 'S'.code.toByte(), 'C'.code.toByte(), '1'.code.toByte())
    const val VERSION: Byte = 1
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val TAG_BYTES = 16
    const val HEADER_BYTES = 4 + 1 + SALT_BYTES + 4 + IV_BYTES
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 10_000_000

    class Header(val salt: ByteArray, val iterations: Int, val iv: ByteArray) {
        fun encode(): ByteArray = ByteBuffer.allocate(HEADER_BYTES)
            .put(MAGIC).put(VERSION).put(salt).putInt(iterations).put(iv)
            .array()
    }

    /** @throws BackupException */
    fun parseHeader(file: ByteArray, minIterations: Int = MIN_ITERATIONS): Header {
        if (file.size < MAGIC.size || !file.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            throw BackupException(BackupException.Reason.NOT_A_BACKUP)
        }
        if (file.size < MAGIC.size + 1) throw BackupException(BackupException.Reason.DAMAGED)
        if (file[MAGIC.size] != VERSION) throw BackupException(BackupException.Reason.UNSUPPORTED_VERSION)
        if (file.size < HEADER_BYTES + TAG_BYTES) throw BackupException(BackupException.Reason.DAMAGED)
        val buf = ByteBuffer.wrap(file, MAGIC.size + 1, HEADER_BYTES - MAGIC.size - 1)
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val iterations = buf.int
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        if (iterations !in minIterations..MAX_ITERATIONS) throw BackupException(BackupException.Reason.DAMAGED)
        return Header(salt, iterations, iv)
    }
}
