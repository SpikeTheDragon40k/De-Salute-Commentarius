package dev.spike.desalute.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM key in the Android Keystore, usable only right after the user authenticates.
 *
 * [unlockedDeviceRequired] is false for current keys. Version 1 keys had it set, and on devices
 * whose face unlock Android rates "weak" (Class 2) such a key stays unusable after a face unlock
 * until the device is unlocked with the PIN. Authentication per use already protects the key.
 */
class KeystoreManager(
    private val alias: String = CURRENT_ALIAS,
    private val unlockedDeviceRequired: Boolean = false,
) : WrappingKeyStore {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    override fun exists(): Boolean = keyStore.containsAlias(alias)

    override fun create() {
        try {
            generate(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generate(strongBox = false)
        }
    }

    private fun generate(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
            .setUnlockedDeviceRequired(unlockedDeviceRequired)
            .setInvalidatedByBiometricEnrollment(false)
            .setIsStrongBoxBacked(strongBox)
            .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    override fun delete() {
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    override fun encryptCipher(): Cipher = cipher { init(Cipher.ENCRYPT_MODE, it) }

    override fun decryptCipher(iv: ByteArray): Cipher =
        cipher { init(Cipher.DECRYPT_MODE, it, GCMParameterSpec(GCM_TAG_BITS, iv)) }

    private inline fun cipher(initialise: Cipher.(SecretKey) -> Unit): Cipher {
        val key = try {
            keyStore.getKey(alias, null) as SecretKey?
        } catch (e: UnrecoverableKeyException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.INVALIDATED, e)
        } ?: throw KeyUnavailableException(KeyUnavailableException.Reason.MISSING)
        return try {
            Cipher.getInstance(TRANSFORMATION).apply { initialise(key) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw KeyUnavailableException(KeyUnavailableException.Reason.INVALIDATED, e)
        }
    }

    companion object {
        /** Version 1 key (unlocked-device-required); only read, then replaced. */
        const val LEGACY_ALIAS = "desalute_db_wrapping_key"
        const val CURRENT_ALIAS = "desalute_db_wrapping_key_v2"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
