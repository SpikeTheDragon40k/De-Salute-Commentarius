package dev.spike.desalute.security

import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository
import androidx.lifecycle.ViewModelStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Software AES-GCM stand-in for the Android Keystore. No user authentication involved. */
class FakeKeyStore : WrappingKeyStore {
    var key: SecretKey? = null
    var invalidated = false

    /** Simulates an unexpected device Keystore failure (not a lost key). */
    var failWith: RuntimeException? = null

    override fun exists() = key != null

    override fun create() {
        failWith?.let { throw it }
        key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        invalidated = false
    }

    override fun delete() {
        key = null
    }

    override fun encryptCipher(): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(Cipher.ENCRYPT_MODE, usableKey())
    }

    override fun decryptCipher(iv: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(Cipher.DECRYPT_MODE, usableKey(), GCMParameterSpec(128, iv))
    }

    private fun usableKey(): SecretKey {
        failWith?.let { throw it }
        if (invalidated) throw KeyUnavailableException(KeyUnavailableException.Reason.INVALIDATED)
        return key ?: throw KeyUnavailableException(KeyUnavailableException.Reason.MISSING)
    }
}

class FakeDatabaseFiles(var present: Boolean = false) : DatabaseFiles {
    override fun exists() = present

    override fun delete() {
        present = false
    }
}

class FakeSession : Session {
    var closed = false
    override val viewModelStore = ViewModelStore()
    override val entries: EntryRepository get() = error("not used in these tests")
    override val medications: MedicationRepository get() = error("not used in these tests")

    override fun close() {
        closed = true
    }
}
