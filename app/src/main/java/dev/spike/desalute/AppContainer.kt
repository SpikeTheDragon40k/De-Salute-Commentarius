package dev.spike.desalute

import android.app.KeyguardManager
import android.content.Context
import dev.spike.desalute.data.AppDatabase
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.data.SettingsRepository
import dev.spike.desalute.data.MedicationWithTimes
import dev.spike.desalute.reminder.DoseAlarms
import dev.spike.desalute.reminder.DosePlanStore
import dev.spike.desalute.reminder.ReminderScheduler
import dev.spike.desalute.security.LockState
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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

    /** One key for the settings and the dose plan, both readable while the diary is locked. */
    private val settingsCipher = KeystoreSettingsCipher()

    val settings = SettingsRepository.create(
        file = File(appContext.noBackupFilesDir, "settings.bin"),
        cipher = settingsCipher,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    /** Null until the settings have been read once (a few milliseconds after start). */
    val currentSettings: StateFlow<AppSettings?> =
        settings.settings.stateIn(appScope, SharingStarted.Eagerly, null)

    val reminderScheduler = ReminderScheduler(appContext, settings, clock)

    val doseAlarms = DoseAlarms(
        context = appContext,
        settings = settings,
        store = DosePlanStore(File(appContext.noBackupFilesDir, "dose_plan.bin"), settingsCipher),
        clock = clock,
    )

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

    /** Set when a dose notification was tapped; the medications screen opens once unlocked. */
    val pendingOpenMedications = MutableStateFlow(false)

    /**
     * Keeps the dose plan in step with the database while it is unlocked (edits, restores, the
     * reminder settings), and drops it when there is no diary at all.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun startDosePlanSync() {
        appScope.launch {
            lockManager.state.flatMapLatest { state ->
                when (state) {
                    is LockState.Unlocked -> combine(
                        state.session.medications.observeAll(),
                        settings.settings.map { it.doseReminders to it.doseShowNames }.distinctUntilChanged(),
                    ) { meds, (enabled, names) -> DosePlanUpdate(meds, enabled, names) }
                        // Locking closes the database under a running query.
                        .catch { }
                    LockState.NeedsSetup -> flowOf(null)
                    else -> emptyFlow()
                }
            }.collect { update ->
                if (update == null) {
                    doseAlarms.clear()
                } else {
                    doseAlarms.replacePlan(update.meds, update.enabled, update.showNames)
                }
            }
        }
    }

    private data class DosePlanUpdate(val meds: List<MedicationWithTimes>, val enabled: Boolean, val showNames: Boolean)
}
