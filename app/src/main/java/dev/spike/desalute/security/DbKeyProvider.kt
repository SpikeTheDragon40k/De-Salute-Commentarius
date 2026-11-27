package dev.spike.desalute.security

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher

/**
 * Creates, wraps and unwraps the random database passphrase.
 *
 * Every method that returns key material returns a fresh array the caller must wipe with
 * `fill(0)` once used.
 */
class DbKeyProvider(
    private val keyStore: WrappingKeyStore,
    private val file: WrappedKeyFile,
    private val random: SecureRandom = SecureRandom(),
) {
    fun hasWrappedKey(): Boolean = file.exists()

    fun keyExists(): Boolean = keyStore.exists()

    /** Creates a new wrapping key and returns the cipher the user must authorise. */
    fun prepareSetup(): Cipher {
        keyStore.delete()
        keyStore.create()
        return keyStore.encryptCipher()
    }

    /** Generates the passphrase, wraps it with the authorised cipher and returns the raw DB key. */
    fun completeSetup(authorisedCipher: Cipher): ByteArray {
        val passphrase = ByteArray(PASSPHRASE_BYTES).also(random::nextBytes)
        try {
            val ciphertext = authorisedCipher.doFinal(passphrase)
            file.write(WrappedKey(authorisedCipher.iv, ciphertext))
            return toSqlCipherRawKey(passphrase)
        } finally {
            passphrase.fill(0)
        }
    }

    /** @throws KeyUnavailableException */
    fun prepareUnlock(): Cipher = keyStore.decryptCipher(file.read().iv)

    /** @throws KeyUnavailableException */
    fun completeUnlock(authorisedCipher: Cipher): ByteArray {
        val wrapped = file.read()
        val passphrase = try {
            authorisedCipher.doFinal(wrapped.ciphertext)
        } catch (e: AEADBadTagException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT, e)
        } catch (e: GeneralSecurityException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT, e)
        }
        try {
            if (passphrase.size != PASSPHRASE_BYTES) {
                throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
            }
            return toSqlCipherRawKey(passphrase)
        } finally {
            passphrase.fill(0)
        }
    }

    fun destroy() {
        keyStore.delete()
        file.delete()
    }

    companion object {
        const val PASSPHRASE_BYTES = 32

        /**
         * SQLCipher "raw key" syntax `x'<hex>'`, which skips SQLCipher's own key derivation
         * (the passphrase is already 256 random bits). Built without any intermediate String.
         */
        fun toSqlCipherRawKey(key: ByteArray): ByteArray {
            val hex = "0123456789abcdef".toByteArray(Charsets.US_ASCII)
            val out = ByteArray(key.size * 2 + 3)
            out[0] = 'x'.code.toByte()
            out[1] = '\''.code.toByte()
            key.forEachIndexed { i, b ->
                val v = b.toInt() and 0xFF
                out[2 + i * 2] = hex[v ushr 4]
                out[3 + i * 2] = hex[v and 0x0F]
            }
            out[out.size - 1] = '\''.code.toByte()
            return out
        }
    }
}
