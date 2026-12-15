package dev.spike.desalute

import android.app.KeyguardManager
import android.content.Context
import dev.spike.desalute.data.AppDatabase
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.data.SettingsRepository
import dev.spike.desalute.reminder.ReminderScheduler
import dev.spike.desalute.security.AutoLock
import dev.spike.desalute.security.BiometricAuthenticator
import dev.spike.desalute.security.DatabaseSession
import dev.spike.desalute.security.DbKeyProvider
import dev.spike.desalute.security.KeystoreManager
import dev.spike.desalute.security.KeystoreSettingsCipher
import dev.spike.desalute.security.LockManager
import dev.spike.desalute.security.SqliteDatabaseFiles
import dev.spike.desalute.security.WrappedKeyFile
import java.io.File
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Manual dependency wiring for the whole app. One instance lives in [DeSaluteApp]. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    /** Lives as long as the process; for work that must outlive a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Read fresh each time so a time-zone change while the app runs is picked up. */
    val clock: () -> Clock = { Clock.systemDefaultZone() }

    val settings = SettingsRepository.create(
        file = File(appContext.noBackupFilesDir, "settings.bin"),
        cipher = KeystoreSettingsCipher(),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    /** Null until the settings have been read once (a few milliseconds after start). */
    val currentSettings: StateFlow<AppSettings?> =
        settings.settings.stateIn(appScope, SharingStarted.Eagerly, null)

    val reminderScheduler = ReminderScheduler(appContext, settings, clock)

    val lockManager = LockManager(
        keyProvider = DbKeyProvider(
            keyStore = KeystoreManager(KeystoreManager.CURRENT_ALIAS, unlockedDeviceRequired = false),
            file = WrappedKeyFile(File(appContext.noBackupFilesDir, "db_key.bin")),
            legacyKeyStore = KeystoreManager(KeystoreManager.LEGACY_ALIAS, unlockedDeviceRequired = true),
        ),
        databaseFiles = SqliteDatabaseFiles(appContext.getDatabasePath(AppDatabase.NAME)),
        isDeviceSecure = { appContext.getSystemService(KeyguardManager::class.java).isDeviceSecure },
        openSession = { rawKey ->
            val db = AppDatabase.open(appContext, rawKey)
            DatabaseSession(EntryRepository(db.entryDao()), MedicationRepository(db.medicationDao()), closeDatabase = db::close)
        },
        isWrongKey = { t ->
            generateSequence(t) { it.cause }.any {
                it is SQLiteNotADatabaseException || it.message?.contains("file is not a database") == true
            }
        },
    )

    val authenticator = BiometricAuthenticator()

    val autoLock = AutoLock(timeoutMs = { (currentSettings.value ?: AppSettings()).autoLock.millis })

    /** Set when the reminder notification was tapped; the diary opens "Add entry" once unlocked. */
    val pendingAddEntry = MutableStateFlow(false)
}
