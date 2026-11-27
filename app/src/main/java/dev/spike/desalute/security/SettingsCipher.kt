package dev.spike.desalute.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small blobs as `IV (12 bytes) || AES-GCM ciphertext+tag`. */
interface BlobCipher {
    fun encrypt(plain: ByteArray): ByteArray

    /** @throws GeneralSecurityException if the blob was tampered with or the key changed. */
    fun decrypt(blob: ByteArray): ByteArray
}

/**
 * Keystore AES-256-GCM key for the settings. Unlike the database key it needs no user
 * authentication and works while the phone is locked, so the reminder can read its schedule.
 * Settings hold no health data.
 */
class KeystoreSettingsCipher(private val alias: String = "desalute_settings_key") : BlobCipher {
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized
    private fun key(): SecretKey {
        (keyStore.getKey(alias, null) as SecretKey?)?.let { return it }
        return try {
            generate(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generate(strongBox = false)
        }
    }

    private fun generate(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setIsStrongBoxBacked(strongBox)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    override fun encrypt(plain: ByteArray): ByteArray = gcmEncrypt(key(), plain)

    override fun decrypt(blob: ByteArray): ByteArray = gcmDecrypt(key(), blob)
}

internal const val GCM_IV_BYTES = 12

/** The IV is chosen by the cipher (the Keystore refuses caller-chosen IVs). */
fun gcmEncrypt(key: SecretKey, plain: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    val iv = cipher.iv
    check(iv.size == GCM_IV_BYTES) { "Unexpected IV length" }
    return iv + cipher.doFinal(plain)
}

fun gcmDecrypt(key: SecretKey, blob: ByteArray): ByteArray {
    if (blob.size <= GCM_IV_BYTES) throw GeneralSecurityException("Blob too short")
    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, GCM_IV_BYTES))
    }
    return cipher.doFinal(blob, GCM_IV_BYTES, blob.size - GCM_IV_BYTES)
}
