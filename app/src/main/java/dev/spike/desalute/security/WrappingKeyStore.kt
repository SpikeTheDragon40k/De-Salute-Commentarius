package dev.spike.desalute.security

import javax.crypto.Cipher

/**
 * The hardware-backed key that wraps (encrypts) the database passphrase.
 * Ciphers returned here must be authorised by the user before use.
 */
interface WrappingKeyStore {
    fun exists(): Boolean

    fun create()

    fun delete()

    /** @throws KeyUnavailableException */
    fun encryptCipher(): Cipher

    /** @throws KeyUnavailableException */
    fun decryptCipher(iv: ByteArray): Cipher
}
