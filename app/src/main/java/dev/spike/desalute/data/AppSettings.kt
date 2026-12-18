package dev.spike.desalute.data

import dev.spike.desalute.ui.theme.ThemeOption
import java.time.DayOfWeek
import java.time.LocalTime

/** LATIN is offered only once unlocked. Stored by name: never rename a constant. */
enum class AppLanguage { SYSTEM, ENGLISH, ITALIAN, LATIN }

/** How often the reminder fires. Stored by name: never rename a constant. */
enum class ReminderFrequency { WEEKLY, CHOSEN_DAYS, DAILY }

/** How the stock summary shows the boxes. Stored by name: never rename a constant. */
enum class StockView { LIST, SHELF }

enum class AutoLockTimeout(val millis: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(60_000),
    FIVE_MINUTES(300_000),
}

/** Everything in the encrypted settings store. Defaults are what a fresh install sees. */
data class AppSettings(
    val reminderEnabled: Boolean = true,
    /** Weekly: the one day. */
    val reminderDay: DayOfWeek = DayOfWeek.MONDAY,
    /** The time used when the same time applies to every day (and for weekly). */
    val reminderTime: LocalTime = LocalTime.of(8, 0),
    /** Settings format version 4 from here to [dayTimes]. */
    val reminderFrequency: ReminderFrequency = ReminderFrequency.WEEKLY,
    /** Chosen days: never empty in practice (the UI keeps at least one). */
    val reminderDays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY),
    /** Chosen days / every day: one time for all, or [dayTimes] per day. */
    val sameTimeEveryDay: Boolean = true,
    /** Per-day times; a day without one uses [reminderTime]. */
    val dayTimes: Map<DayOfWeek, LocalTime> = emptyMap(),
    /**
     * Settings format version 5: what a week needs to be complete. Empty = everything optional
     * (the default for new installs); records and backups from before 1.7.0 read as all three.
     */
    val requiredMeasures: Set<RequiredMeasure> = emptySet(),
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
    /** Lingua Latina unlocked (settings format version 3). */
    val latinUnlocked: Boolean = false,
    /** Settings format version 6: notify at each scheduled dose time. */
    val doseReminders: Boolean = true,
    /** Show medication names in dose notifications; off = a generic text until unlocked. */
    val doseShowNames: Boolean = false,
    /** Settings format version 7: list or shelf for the stock summary. */
    val stockView: StockView = StockView.LIST,
)
