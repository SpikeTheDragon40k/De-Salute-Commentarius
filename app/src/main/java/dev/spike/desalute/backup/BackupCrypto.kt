package dev.spike.desalute.backup

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Passphrase-based encryption for backup files: PBKDF2-HMAC-SHA256 then AES-256-GCM. */
object BackupCrypto {
    const val MIN_PASSPHRASE_LENGTH = 12

    fun encrypt(
        plain: ByteArray,
        passphrase: CharArray,
        iterations: Int = BackupFormat.DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val salt = ByteArray(BackupFormat.SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(BackupFormat.IV_BYTES).also(random::nextBytes)
        val header = BackupFormat.Header(salt, iterations, iv).encode()
        val key = deriveKey(passphrase, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(BackupFormat.TAG_BYTES * 8, iv))
            cipher.updateAAD(header)
            return header + cipher.doFinal(plain)
        } finally {
            key.fill(0)
        }
    }

    /** @throws BackupException */
    fun decrypt(
        file: ByteArray,
        passphrase: CharArray,
        minIterations: Int = BackupFormat.MIN_ITERATIONS,
    ): ByteArray {
        val header = BackupFormat.parseHeader(file, minIterations)
        val key = deriveKey(passphrase, header.salt, header.iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(BackupFormat.TAG_BYTES * 8, header.iv),
            )
            cipher.updateAAD(file, 0, BackupFormat.HEADER_BYTES)
            return cipher.doFinal(file, BackupFormat.HEADER_BYTES, file.size - BackupFormat.HEADER_BYTES)
        } catch (e: AEADBadTagException) {
            throw BackupException(BackupException.Reason.AUTHENTICATION_FAILED, e)
        } catch (e: GeneralSecurityException) {
            throw BackupException(BackupException.Reason.DAMAGED, e)
        } finally {
            key.fill(0)
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
