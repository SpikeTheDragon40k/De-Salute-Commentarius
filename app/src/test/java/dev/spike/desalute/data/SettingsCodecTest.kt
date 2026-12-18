package dev.spike.desalute.data

import dev.spike.desalute.security.gcmDecrypt
import dev.spike.desalute.security.gcmEncrypt
import dev.spike.desalute.ui.theme.ThemeOption
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.DayOfWeek
import java.time.LocalTime
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsCodecTest {
    private val custom = AppSettings(
        reminderEnabled = false,
        reminderDay = DayOfWeek.FRIDAY,
        reminderTime = LocalTime.of(21, 45),
        language = AppLanguage.ITALIAN,
        theme = ThemeOption.DRACULA,
        romanusUnlocked = true,
        autoLock = AutoLockTimeout.IMMEDIATELY,
        pdfName = "Màrio Rossi ✓",
        lastBackupAt = 1_790_000_000_000,
        reminderOnboardingDone = true,
    )

    @Test
    fun roundTripDefaults() {
        assertEquals(AppSettings(), SettingsCodec.decode(SettingsCodec.encode(AppSettings())))
    }

    @Test
    fun roundTripCustom() {
        assertEquals(custom, SettingsCodec.decode(SettingsCodec.encode(custom)))
    }

    @Test
    fun unknownEnumNamesFallBackToDefaults() {
        val bytes = ByteArrayOutputStream().also { b ->
            DataOutputStream(b).use {
                it.writeInt(1); it.writeBoolean(true); it.writeUTF("FUNDAY"); it.writeInt(480)
                it.writeUTF("KLINGON"); it.writeUTF("NEON"); it.writeBoolean(false); it.writeUTF("NEVER")
                it.writeUTF(""); it.writeLong(-1); it.writeBoolean(false)
            }
        }.toByteArray()
        // A version 1 record also predates optional measurements: all three were required.
        assertEquals(AppSettings(requiredMeasures = Completeness.ALL), SettingsCodec.decode(bytes))
    }

    @Test
    fun truncatedDataIsRejected() {
        val bytes = SettingsCodec.encode(custom)
        assertThrows(IOException::class.java) { SettingsCodec.decode(bytes.copyOf(bytes.size - 3)) }
    }

    @Test
    fun badVersionIsRejected() {
        assertThrows(IOException::class.java) { SettingsCodec.decode(byteArrayOf(0, 0, 0, 0)) }
    }

    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun encryptedBlobRoundTripsAndHidesContent() {
        val blob = gcmEncrypt(key, SettingsCodec.encode(custom))
        assertFalse(String(blob, Charsets.ISO_8859_1).contains("Rossi"))
        assertEquals(custom, SettingsCodec.decode(gcmDecrypt(key, blob)))
    }

    @Test
    fun tamperedBlobIsRejected() {
        val blob = gcmEncrypt(key, SettingsCodec.encode(custom))
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { gcmDecrypt(key, blob) }
    }

    @Test
    fun wrongKeyIsRejected() {
        val blob = gcmEncrypt(key, SettingsCodec.encode(custom))
        val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertThrows(GeneralSecurityException::class.java) { gcmDecrypt(other, blob) }
    }

    @Test
    fun tooShortBlobIsRejected() {
        assertThrows(GeneralSecurityException::class.java) { gcmDecrypt(key, ByteArray(5)) }
    }

    /**
     * Bytes added by version 4 (frequency name, day mask, same-time flag, 7 per-day times),
     * 5 (required mask) and 6 (two dose flags) and 7 (stock view name).
     */
    private fun v4Tail(s: AppSettings) = 2 + s.reminderFrequency.name.length + 4 + 1 + 7 * 4 + 4 + V6_TAIL + v7Tail(s)

    private val V6_TAIL = 2

    private fun v7Tail(s: AppSettings) = 2 + s.stockView.name.length

    @Test
    fun legioBestRoundTripsAndVersion1ReadsAsZero() {
        val s = AppSettings(legioBest = 1234)
        assertEquals(1234, SettingsCodec.decode(SettingsCodec.encode(s)).legioBest)
        // A version 1 record (written by 1.0-1.3) has no score field.
        val v1 = SettingsCodec.encode(custom).let { it.copyOf(it.size - v4Tail(custom) - 1 - 4) }
        v1[3] = 1
        val back = SettingsCodec.decode(v1)
        assertEquals(0, back.legioBest)
        assertEquals(custom.pdfName, back.pdfName)
    }

    @Test
    fun latinRoundTripsAndOlderVersionsReadAsLocked() {
        val s = AppSettings(latinUnlocked = true, language = AppLanguage.LATIN)
        val back = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(true, back.latinUnlocked)
        assertEquals(AppLanguage.LATIN, back.language)
        // A version 2 record (1.4.0) ends with the Legio score.
        val v2 = SettingsCodec.encode(custom.copy(legioBest = 9)).let { it.copyOf(it.size - v4Tail(custom) - 1) }
        v2[3] = 2
        val old = SettingsCodec.decode(v2)
        assertEquals(false, old.latinUnlocked)
        assertEquals(9, old.legioBest)
    }

    @Test
    fun reminderFrequencyRoundTrips() {
        val s = custom.copy(
            reminderFrequency = ReminderFrequency.CHOSEN_DAYS,
            reminderDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY),
            sameTimeEveryDay = false,
            dayTimes = mapOf(DayOfWeek.MONDAY to LocalTime.of(7, 5), DayOfWeek.SUNDAY to LocalTime.of(23, 59)),
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val daily = AppSettings(reminderFrequency = ReminderFrequency.DAILY)
        assertEquals(daily, SettingsCodec.decode(SettingsCodec.encode(daily)))
    }

    @Test
    fun requiredMeasuresRoundTripAndVersion4ReadsAsAllThree() {
        for (required in listOf(emptySet(), setOf(RequiredMeasure.WEIGHT), Completeness.ALL)) {
            val s = custom.copy(requiredMeasures = required)
            assertEquals(required, SettingsCodec.decode(SettingsCodec.encode(s)).requiredMeasures)
        }
        // A version 4 record (1.6.x) has no mask: a week needed all three then.
        val v4 = SettingsCodec.encode(custom.copy(requiredMeasures = emptySet())).let { it.copyOf(it.size - 4 - V6_TAIL - v7Tail(custom)) }
        v4[3] = 4
        val old = SettingsCodec.decode(v4)
        assertEquals(Completeness.ALL, old.requiredMeasures)
        assertEquals(custom.pdfName, old.pdfName)
    }

    @Test
    fun doseSettingsRoundTripAndVersion5ReadsAsDefaults() {
        val s = custom.copy(doseReminders = false, doseShowNames = true)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val v5 = SettingsCodec.encode(s).let { it.copyOf(it.size - V6_TAIL - v7Tail(s)) }
        v5[3] = 5
        val old = SettingsCodec.decode(v5)
        assertEquals(true, old.doseReminders)
        assertEquals(false, old.doseShowNames)
        assertEquals(custom.pdfName, old.pdfName)
    }

    @Test
    fun stockViewRoundTripsAndVersion6ReadsAsList() {
        val s = custom.copy(stockView = StockView.SHELF, doseShowNames = true)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val v6 = SettingsCodec.encode(s).let { it.copyOf(it.size - v7Tail(s)) }
        v6[3] = 6
        val old = SettingsCodec.decode(v6)
        assertEquals(StockView.LIST, old.stockView)
        assertEquals(true, old.doseShowNames)
    }

    @Test
    fun newInstallsHaveEverythingOptional() {
        assertEquals(emptySet<RequiredMeasure>(), AppSettings().requiredMeasures)
    }

    @Test
    fun version3RecordsKeepTheWeeklyReminder() {
        val v3 = SettingsCodec.encode(custom.copy(latinUnlocked = true)).let { it.copyOf(it.size - v4Tail(custom)) }
        v3[3] = 3
        val old = SettingsCodec.decode(v3)
        assertEquals(ReminderFrequency.WEEKLY, old.reminderFrequency)
        assertEquals(setOf(DayOfWeek.FRIDAY), old.reminderDays)
        assertEquals(true, old.sameTimeEveryDay)
        assertEquals(emptyMap<DayOfWeek, LocalTime>(), old.dayTimes)
        assertEquals(true, old.latinUnlocked)
        assertEquals(custom.reminderTime, old.reminderTime)
    }
}
