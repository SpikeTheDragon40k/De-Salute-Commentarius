package dev.spike.desalute.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Plain binary encoding of [AppSettings] (encrypted separately).
 *
 * Fields are written in a fixed order after a format version. To add a field: append it, bump
 * [VERSION], and read it only when the stored version is new enough. Enums are stored by name;
 * an unknown name falls back to the default, so a downgrade never fails to read.
 */
object SettingsCodec {
    const val VERSION = 7

    fun encode(s: AppSettings): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(VERSION)
            out.writeBoolean(s.reminderEnabled)
            out.writeUTF(s.reminderDay.name)
            out.writeInt(s.reminderTime.toSecondOfDay() / 60)
            out.writeUTF(s.language.name)
            out.writeUTF(s.theme.name)
            out.writeBoolean(s.romanusUnlocked)
            out.writeUTF(s.autoLock.name)
            out.writeUTF(s.pdfName)
            out.writeLong(s.lastBackupAt ?: -1L)
            out.writeBoolean(s.reminderOnboardingDone)
            out.writeInt(s.legioBest) // version 2
            out.writeBoolean(s.latinUnlocked) // version 3
            // version 4: reminder frequency, chosen days (bit mask, Monday = bit 0), per-day times
            out.writeUTF(s.reminderFrequency.name)
            out.writeInt(s.reminderDays.fold(0) { mask, d -> mask or (1 shl (d.value - 1)) })
            out.writeBoolean(s.sameTimeEveryDay)
            for (d in DayOfWeek.entries) out.writeInt(s.dayTimes[d]?.let { it.toSecondOfDay() / 60 } ?: -1)
            // version 5: required measurements as a bit mask (bit = ordinal)
            out.writeInt(s.requiredMeasures.fold(0) { mask, m -> mask or (1 shl m.ordinal) })
            // version 6: dose reminders
            out.writeBoolean(s.doseReminders)
            out.writeBoolean(s.doseShowNames)
            out.writeUTF(s.stockView.name) // version 7
        }
        return bytes.toByteArray()
    }

    /** @throws IOException if the bytes are not a settings record this version can read. */
    fun decode(bytes: ByteArray): AppSettings {
        val d = AppSettings()
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val version = input.readInt()
            if (version < 1) throw IOException("Unknown settings version $version")
            val reminderEnabled = input.readBoolean()
            val reminderDay = enumOr(input.readUTF(), d.reminderDay)
            val minuteOfDay = input.readInt()
            val language = enumOr(input.readUTF(), d.language)
            val theme = enumOr(input.readUTF(), d.theme)
            val romanus = input.readBoolean()
            val autoLock = enumOr(input.readUTF(), d.autoLock)
            val pdfName = input.readUTF()
            val lastBackup = input.readLong()
            val onboardingDone = input.readBoolean()
            val legioBest = if (version >= 2) input.readInt().coerceAtLeast(0) else 0
            val latinUnlocked = if (version >= 3) input.readBoolean() else false
            var frequency = d.reminderFrequency
            var days = d.reminderDays
            var sameTime = d.sameTimeEveryDay
            val dayTimes = mutableMapOf<DayOfWeek, LocalTime>()
            if (version >= 4) {
                frequency = enumOr(input.readUTF(), d.reminderFrequency)
                val mask = input.readInt()
                days = DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
                sameTime = input.readBoolean()
                for (day in DayOfWeek.entries) {
                    val m = input.readInt()
                    if (m in 0 until 24 * 60) dayTimes[day] = LocalTime.of(m / 60, m % 60)
                }
            }
            // Before version 5 a week always needed all three.
            val required = if (version >= 5) {
                val mask = input.readInt()
                RequiredMeasure.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()
            } else {
                Completeness.ALL
            }
            val doseReminders = if (version >= 6) input.readBoolean() else d.doseReminders
            val doseShowNames = if (version >= 6) input.readBoolean() else d.doseShowNames
            val stockView = if (version >= 7) enumOr(input.readUTF(), d.stockView) else d.stockView
            // Fields added in later versions are read here, guarded by `if (version >= N)`.
            return AppSettings(
                reminderEnabled = reminderEnabled,
                reminderDay = reminderDay,
                reminderTime = if (minuteOfDay in 0 until 24 * 60) {
                    LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
                } else {
                    d.reminderTime
                },
                language = language,
                theme = theme,
                romanusUnlocked = romanus,
                autoLock = autoLock,
                pdfName = pdfName,
                lastBackupAt = lastBackup.takeIf { it >= 0 },
                reminderOnboardingDone = onboardingDone,
                legioBest = legioBest,
                latinUnlocked = latinUnlocked,
                reminderFrequency = frequency,
                // Before version 4 the only day was the weekly one.
                reminderDays = days.ifEmpty { setOf(reminderDay) }.let { if (version >= 4) it else setOf(reminderDay) },
                sameTimeEveryDay = sameTime,
                dayTimes = dayTimes,
                requiredMeasures = required,
                doseReminders = doseReminders,
                doseShowNames = doseShowNames,
                stockView = stockView,
            )
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
