package dev.spike.desalute

import android.app.KeyguardManager
import android.content.Context
import dev.spike.desalute.data.AppDatabase
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.security.AutoLock
import dev.spike.desalute.security.BiometricAuthenticator
import dev.spike.desalute.security.DatabaseSession
import dev.spike.desalute.security.DbKeyProvider
import dev.spike.desalute.security.KeystoreManager
import dev.spike.desalute.security.LockManager
import dev.spike.desalute.security.SqliteDatabaseFiles
import dev.spike.desalute.security.WrappedKeyFile
import dev.spike.desalute.ui.theme.ThemeOption
import java.io.File
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual dependency wiring for the whole app. One instance lives in [DeSaluteApp].
 *
 * The theme choice and auto-lock timeout are fixed in memory until the encrypted settings
 * store arrives.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val lockManager = LockManager(
        keyProvider = DbKeyProvider(
            keyStore = KeystoreManager(),
            file = WrappedKeyFile(File(appContext.noBackupFilesDir, "db_key.bin")),
        ),
        databaseFiles = SqliteDatabaseFiles(appContext.getDatabasePath(AppDatabase.NAME)),
        isDeviceSecure = { appContext.getSystemService(KeyguardManager::class.java).isDeviceSecure },
        openSession = { rawKey ->
            val db = AppDatabase.open(appContext, rawKey)
            DatabaseSession(EntryRepository(db.entryDao()), closeDatabase = db::close)
        },
    )

    val authenticator = BiometricAuthenticator()

    val autoLock = AutoLock(timeoutMs = DEFAULT_AUTO_LOCK_MS)

    /** Read fresh each time so a time-zone change while the app runs is picked up. */
    val clock: () -> Clock = { Clock.systemDefaultZone() }

    private val _themeOption = MutableStateFlow(ThemeOption.SYSTEM)
    val themeOption: StateFlow<ThemeOption> = _themeOption.asStateFlow()

    fun setThemeOption(option: ThemeOption) {
        _themeOption.value = option
    }

    private companion object {
        const val DEFAULT_AUTO_LOCK_MS = 60_000L
    }
}
