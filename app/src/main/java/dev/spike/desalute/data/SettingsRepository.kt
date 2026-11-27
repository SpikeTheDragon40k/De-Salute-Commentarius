package dev.spike.desalute.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dev.spike.desalute.security.BlobCipher
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** DataStore serializer that keeps the whole settings record encrypted on disk. */
class EncryptedSettingsSerializer(private val cipher: BlobCipher) : Serializer<AppSettings> {
    override val defaultValue = AppSettings()

    override suspend fun readFrom(input: InputStream): AppSettings {
        val blob = input.readBytes()
        if (blob.isEmpty()) return defaultValue
        return try {
            SettingsCodec.decode(cipher.decrypt(blob))
        } catch (e: GeneralSecurityException) {
            throw CorruptionException("Settings cannot be decrypted", e)
        } catch (e: IOException) {
            throw CorruptionException("Settings cannot be read", e)
        }
    }

    override suspend fun writeTo(t: AppSettings, output: OutputStream) {
        output.write(cipher.encrypt(SettingsCodec.encode(t)))
    }
}

class SettingsRepository(private val store: DataStore<AppSettings>) {
    val settings: Flow<AppSettings> = store.data

    suspend fun current(): AppSettings = store.data.first()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        store.updateData(change)
    }

    companion object {
        /**
         * Unreadable settings (e.g. the settings key was reset) fall back to defaults: they hold
         * preferences only, never diary data.
         */
        fun create(file: File, cipher: BlobCipher, scope: CoroutineScope) = SettingsRepository(
            DataStoreFactory.create(
                serializer = EncryptedSettingsSerializer(cipher),
                corruptionHandler = ReplaceFileCorruptionHandler { AppSettings() },
                scope = scope,
                produceFile = { file },
            ),
        )
    }
}
