package dev.spike.desalute.data

import dev.spike.desalute.ui.theme.ThemeOption
import java.time.DayOfWeek
import java.time.LocalTime

enum class AppLanguage { SYSTEM, ENGLISH, ITALIAN }

enum class AutoLockTimeout(val millis: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(60_000),
    FIVE_MINUTES(300_000),
}

/** Everything in the encrypted settings store. Defaults are what a fresh install sees. */
data class AppSettings(
    val reminderEnabled: Boolean = true,
    val reminderDay: DayOfWeek = DayOfWeek.MONDAY,
    val reminderTime: LocalTime = LocalTime.of(8, 0),
    val language: AppLanguage = AppLanguage.SYSTEM,
    val theme: ThemeOption = ThemeOption.SYSTEM,
    val romanusUnlocked: Boolean = false,
    val autoLock: AutoLockTimeout = AutoLockTimeout.ONE_MINUTE,
    /** Optional name printed on the PDF report; empty by default. */
    val pdfName: String = "",
    /** Epoch milliseconds of the last backup, or null if there is none. */
    val lastBackupAt: Long? = null,
    /** True once the first-run reminder step has been shown. */
    val reminderOnboardingDone: Boolean = false,
    /** Best Legio Currit score, in paces (settings format version 2). */
    val legioBest: Int = 0,
)
