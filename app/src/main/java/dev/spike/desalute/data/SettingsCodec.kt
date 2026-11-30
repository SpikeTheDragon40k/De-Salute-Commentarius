package dev.spike.desalute.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.LocalTime

/**
 * Plain binary encoding of [AppSettings] (encrypted separately).
 *
 * Fields are written in a fixed order after a format version. To add a field: append it, bump
 * [VERSION], and read it only when the stored version is new enough. Enums are stored by name;
 * an unknown name falls back to the default, so a downgrade never fails to read.
 */
object SettingsCodec {
    const val VERSION = 3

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
            )
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
