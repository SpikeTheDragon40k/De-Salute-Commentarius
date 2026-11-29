package dev.spike.desalute.security

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher

/**
 * Creates, wraps and unwraps the random database passphrase.
 *
 * New installs wrap it with [keyStore]. An install made by 1.0/1.1.0 wrapped it with
 * [legacyKeyStore]; after the next successful unlock it is re-wrapped with [keyStore]
 * ([prepareUpgrade] / [completeUpgrade]) and the legacy key is deleted.
 *
 * Every method that returns key material returns a fresh array the caller must wipe with
 * `fill(0)` once used.
 */
class DbKeyProvider(
    private val keyStore: WrappingKeyStore,
    private val file: WrappedKeyFile,
    private val legacyKeyStore: WrappingKeyStore? = null,
    private val random: SecureRandom = SecureRandom(),
) {
    fun hasWrappedKey(): Boolean = file.exists()

    /** Whether the key that wrapped the stored passphrase is still in the Keystore. */
    fun keyExists(): Boolean = try {
        storeFor(file.read().keyVersion).exists()
    } catch (_: KeyUnavailableException) {
        keyStore.exists()
    }

    /** True while the passphrase is still wrapped by the version 1 key. */
    fun usesLegacyKey(): Boolean = try {
        file.read().keyVersion == WrappedKey.LEGACY_KEY_VERSION
    } catch (_: KeyUnavailableException) {
        false
    }

    private fun storeFor(version: Int): WrappingKeyStore = when (version) {
        WrappedKey.CURRENT_KEY_VERSION -> keyStore
        WrappedKey.LEGACY_KEY_VERSION -> legacyKeyStore ?: throw KeyUnavailableException(KeyUnavailableException.Reason.MISSING)
        else -> throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
    }

    /** Creates a new wrapping key and returns the cipher the user must authorise. */
    fun prepareSetup(): Cipher {
        legacyKeyStore?.delete()
        keyStore.delete()
        keyStore.create()
        return keyStore.encryptCipher()
    }

    /** Generates the passphrase, wraps it with the authorised cipher and returns the raw DB key. */
    fun completeSetup(authorisedCipher: Cipher): ByteArray {
        val passphrase = ByteArray(PASSPHRASE_BYTES).also(random::nextBytes)
        try {
            wrap(authorisedCipher, passphrase)
            return toSqlCipherRawKey(passphrase)
        } finally {
            passphrase.fill(0)
        }
    }

    private fun wrap(authorisedCipher: Cipher, passphrase: ByteArray) {
        val ciphertext = authorisedCipher.doFinal(passphrase)
        file.write(WrappedKey(authorisedCipher.iv, ciphertext, WrappedKey.CURRENT_KEY_VERSION))
    }

    /** @throws KeyUnavailableException */
    fun prepareUnlock(): Cipher {
        val wrapped = file.read()
        return storeFor(wrapped.keyVersion).decryptCipher(wrapped.iv)
    }

    /** The 32-byte passphrase itself (not the SQLCipher key); wipe it after use. @throws KeyUnavailableException */
    fun unwrapPassphrase(authorisedCipher: Cipher): ByteArray {
        val wrapped = file.read()
        val passphrase = try {
            authorisedCipher.doFinal(wrapped.ciphertext)
        } catch (e: AEADBadTagException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT, e)
        } catch (e: GeneralSecurityException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT, e)
        }
        if (passphrase.size != PASSPHRASE_BYTES) {
            passphrase.fill(0)
            throw KeyUnavailableException(KeyUnavailableException.Reason.CORRUPT)
        }
        return passphrase
    }

    /** @throws KeyUnavailableException */
    fun completeUnlock(authorisedCipher: Cipher): ByteArray {
        val passphrase = unwrapPassphrase(authorisedCipher)
        try {
            return toSqlCipherRawKey(passphrase)
        } finally {
            passphrase.fill(0)
        }
    }

    /** Creates the current key for re-wrapping; returns the cipher the user must authorise. */
    fun prepareUpgrade(): Cipher {
        keyStore.delete()
        keyStore.create()
        return keyStore.encryptCipher()
    }

    /**
     * Re-wraps [passphrase] with the current key, then deletes the legacy key. The file is
     * replaced atomically, so an interruption leaves the old, still-working wrapping in place.
     */
    fun completeUpgrade(authorisedCipher: Cipher, passphrase: ByteArray) {
        wrap(authorisedCipher, passphrase)
        legacyKeyStore?.delete()
    }

    fun destroy() {
        keyStore.delete()
        legacyKeyStore?.delete()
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
