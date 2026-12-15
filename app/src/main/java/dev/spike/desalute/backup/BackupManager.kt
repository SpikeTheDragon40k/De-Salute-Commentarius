package dev.spike.desalute.backup

import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.data.SettingsRepository
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock

/** A decrypted, validated backup waiting for the user to confirm the restore. */
class RestorePreview(val payload: BackupPayload) {
    val entryCount get() = payload.entries.size
    val firstMeasuredAt get() = payload.entries.minOfOrNull { it.entry.measuredAt }
    val lastMeasuredAt get() = payload.entries.maxOfOrNull { it.entry.measuredAt }
    val medicationCount get() = payload.medications.size
}

class BackupManager(
    private val entries: EntryRepository,
    private val medications: MedicationRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Clock,
    private val iterations: Int = BackupFormat.DEFAULT_ITERATIONS,
) {
    /** Encrypts the whole diary into [out]. The caller wipes [passphrase] afterwards. */
    suspend fun create(passphrase: CharArray, out: OutputStream) {
        require(passphrase.size >= BackupCrypto.MIN_PASSPHRASE_LENGTH) { "Passphrase too short" }
        val now = clock().millis()
        val plain = BackupCodec.encode(
            BackupPayload(now, entries.getAll(), settings.current(), medications.getAll(), medications.getAllLogs()),
        )
        try {
            out.write(BackupCrypto.encrypt(plain, passphrase, iterations))
            out.flush()
        } finally {
            plain.fill(0)
        }
        settings.update { it.copy(lastBackupAt = now) }
    }

    /** @throws BackupException */
    fun read(input: InputStream, passphrase: CharArray): RestorePreview {
        val bytes = input.readNBytes(MAX_FILE_BYTES + 1)
        if (bytes.size > MAX_FILE_BYTES) throw BackupException(BackupException.Reason.TOO_LARGE)
        val plain = BackupCrypto.decrypt(bytes, passphrase)
        try {
            return RestorePreview(BackupCodec.decode(plain, clock().millis()))
        } finally {
            plain.fill(0)
        }
    }

    /** Replaces the whole diary, the medications and the preferences with the backup's. */
    suspend fun restore(preview: RestorePreview) {
        entries.replaceAll(preview.payload.entries)
        medications.replaceAll(preview.payload.medications, preview.payload.doseLogs)
        val restored = preview.payload.settings
        settings.update { current ->
            restored.copy(
                reminderOnboardingDone = current.reminderOnboardingDone,
                lastBackupAt = current.lastBackupAt,
            )
        }
    }

    private companion object {
        const val MAX_FILE_BYTES = 16 * 1024 * 1024
    }
}
