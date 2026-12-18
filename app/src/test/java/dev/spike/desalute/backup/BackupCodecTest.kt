package dev.spike.desalute.backup

import dev.spike.desalute.data.AppLanguage
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.AutoLockTimeout
import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import dev.spike.desalute.data.ReminderFrequency
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.data.Completeness
import dev.spike.desalute.data.DoseLog
import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.Medication
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationWithTimes
import dev.spike.desalute.data.StockView
import dev.spike.desalute.ui.theme.ThemeOption
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {
    private val now = 1_790_000_000_000L

    private fun entry(
        at: Long = now - 86_400_000,
        sys: Int? = 130,
        dia: Int? = 85,
        pulse: Int? = 70,
        note: String? = "note \"quoted\"\nline",
        readings: List<GlucoseReading> = listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 95)),
    ) = EntryWithReadings(Entry(0, at, "Europe/Rome", sys, dia, pulse, note, at, at + 5), readings)

    private val settings = AppSettings(
        reminderEnabled = false, reminderDay = DayOfWeek.SUNDAY, reminderTime = LocalTime.of(7, 15),
        language = AppLanguage.ITALIAN, theme = ThemeOption.DRACULA, romanusUnlocked = true,
        autoLock = AutoLockTimeout.FIVE_MINUTES, pdfName = "Mario",
    )

    private fun payload(vararg e: EntryWithReadings) = BackupPayload(now, e.toList(), settings)

    private fun roundTrip(p: BackupPayload) = BackupCodec.decode(BackupCodec.encode(p), now)

    private fun invalid(p: BackupPayload) = assertEquals(
        BackupException.Reason.INVALID_CONTENT,
        assertThrows(BackupException::class.java) { roundTrip(p) }.reason,
    )

    @Test
    fun roundTripsEntriesAndSettings() {
        val p = payload(entry(), entry(note = null, readings = listOf(
            GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 20),
            GlucoseReading(context = GlucoseContext.POST_MEAL, valueMgDl = 600, measuredAt = now - 1000),
        )))
        val back = roundTrip(p)
        assertEquals(p.createdAt, back.createdAt)
        assertEquals(p.entries, back.entries)
        assertEquals(settings, back.settings)
    }

    @Test
    fun deviceSpecificSettingsAreNotRestored() {
        val p = BackupPayload(now, emptyList(), settings.copy(lastBackupAt = 5, reminderOnboardingDone = true))
        val back = roundTrip(p).settings
        assertEquals(null, back.lastBackupAt)
        assertEquals(false, back.reminderOnboardingDone)
    }

    @Test
    fun rejectsImplausibleValues() {
        invalid(payload(entry(sys = 300)))
        invalid(payload(entry(sys = 120, dia = 120)))
        invalid(payload(entry(pulse = 10)))
        invalid(payload(entry(note = "x".repeat(501))))
        invalid(payload(entry(at = now + 3 * 86_400_000L)))
        invalid(payload(entry(readings = listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 900)))))
        invalid(payload(entry(sys = null, dia = null, pulse = null, readings = emptyList()))) // nothing measured
        invalid(payload(entry(pulse = null))) // pressure without pulse
        invalid(payload(entry(readings = List(21) { GlucoseReading(context = GlucoseContext.OTHER, valueMgDl = 90) })))
    }

    private fun decodeText(json: String) = assertThrows(BackupException::class.java) {
        BackupCodec.decode(json.toByteArray(), now)
    }.reason

    @Test
    fun rejectsMalformedDocuments() {
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText("not json"))
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText("[]"))
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText("{\"payloadVersion\":1}"))
        val good = String(BackupCodec.encode(payload(entry())))
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText(good.replace("\"Europe/Rome\"", "\"Mars/Olympus\"")))
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText(good.replace("\"FASTING\"", "\"SNACK\"")))
        assertEquals(BackupException.Reason.INVALID_CONTENT, decodeText(good.replace("\"systolic\":130", "\"systolic\":\"130\"")))
    }

    @Test
    fun newerPayloadVersionIsRefused() {
        val good = String(BackupCodec.encode(payload()))
        assertEquals(BackupException.Reason.UNSUPPORTED_VERSION, decodeText(good.replace("\"payloadVersion\":4", "\"payloadVersion\":5")))
    }

    @Test
    fun unknownSettingNamesFallBackToDefaults() {
        val good = String(BackupCodec.encode(payload()))
        val back = BackupCodec.decode(good.replace("\"DRACULA\"", "\"NEON\"").toByteArray(), now)
        assertEquals(ThemeOption.SYSTEM, back.settings.theme)
    }

    @Test
    fun partialEntriesRoundTrip() {
        val p = payload(
            entry(sys = null, dia = null, pulse = null, readings = listOf(GlucoseReading(context = GlucoseContext.BEDTIME, valueMgDl = 130))),
            entry(readings = emptyList()),
        )
        assertEquals(p.entries, roundTrip(p).entries)
    }

    @Test
    fun versionOneBackupsStillRestore() {
        // Exactly what v1.0.0 wrote: payloadVersion 1, every entry complete.
        val v1 = """{"app":"De Salute Commentarius","payloadVersion":1,"createdAt":$now,"entries":[""" +
            """{"measuredAt":${now - 1000},"zoneId":"Europe/Rome","systolic":130,"diastolic":85,"pulse":70,"note":null,""" +
            """"createdAt":1,"updatedAt":2,"glucose":[{"context":"FASTING","valueMgDl":95,"measuredAt":null}]}],""" +
            """"settings":{"reminderEnabled":true,"reminderDay":"MONDAY","reminderMinuteOfDay":480,"language":"SYSTEM",""" +
            """"theme":"SYSTEM","romanusUnlocked":false,"autoLock":"ONE_MINUTE","pdfName":""}}"""
        val back = BackupCodec.decode(v1.toByteArray(), now)
        assertEquals(1, back.entries.size)
        assertEquals(130, back.entries.single().entry.systolic)
        assertEquals(95, back.entries.single().fastingGlucose?.valueMgDl)
    }

    private fun withWeight(g: Int?, readings: List<GlucoseReading> = listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 95))) =
        entry(readings = readings).let { it.copy(entry = it.entry.copy(weightGrams = g)) }

    @Test
    fun weightRoundTripsAndCanBeTheOnlyValue() {
        val onlyWeight = withWeight(72_400, readings = emptyList()).let {
            it.copy(entry = it.entry.copy(systolic = null, diastolic = null, pulse = null))
        }
        val p = payload(withWeight(80_100), onlyWeight)
        assertEquals(p.entries, roundTrip(p).entries)
    }

    @Test
    fun implausibleWeightIsRejected() {
        invalid(payload(withWeight(19_900)))
        invalid(payload(withWeight(350_100)))
        invalid(payload(withWeight(72_450))) // not a multiple of 100 g
    }

    @Test
    fun version2BackupsRestoreWithoutWeight() {
        val v3 = String(BackupCodec.encode(payload(withWeight(null))))
        val v2 = v3.replace("\"payloadVersion\":4", "\"payloadVersion\":2").replace(",\"weightGrams\":null", "")
        val back = BackupCodec.decode(v2.toByteArray(), now)
        assertEquals(null, back.entries.single().entry.weightGrams)
    }

    @Test
    fun latinUnlockTravelsWithTheBackupAndIsOptional() {
        val p = BackupPayload(now, emptyList(), settings.copy(latinUnlocked = true, language = AppLanguage.LATIN))
        val back = roundTrip(p).settings
        assertEquals(true, back.latinUnlocked)
        assertEquals(AppLanguage.LATIN, back.language)
        val without = String(BackupCodec.encode(p)).replace(",\"latinUnlocked\":true", "")
        assertEquals(false, BackupCodec.decode(without.toByteArray(), now).settings.latinUnlocked)
    }

    @Test
    fun requiredMeasuresTravelWithTheBackupAndOlderBackupsNeedAllThree() {
        val p = BackupPayload(now, emptyList(), settings.copy(requiredMeasures = setOf(RequiredMeasure.WEIGHT)))
        assertEquals(setOf(RequiredMeasure.WEIGHT), roundTrip(p).settings.requiredMeasures)
        val none = BackupPayload(now, emptyList(), settings.copy(requiredMeasures = emptySet()))
        assertEquals(emptySet<RequiredMeasure>(), roundTrip(none).settings.requiredMeasures)
        // A 1.6.x backup has no key: a week needed all three then.
        val old = String(BackupCodec.encode(p)).replace(",\"requiredMeasures\":[\"WEIGHT\"]", "")
        assertFalse(old.contains("requiredMeasures"))
        assertEquals(Completeness.ALL, BackupCodec.decode(old.toByteArray(), now).settings.requiredMeasures)
    }

    @Test
    fun reminderFrequencyTravelsWithTheBackupAndIsOptional() {
        val s = settings.copy(
            reminderDay = DayOfWeek.TUESDAY,
            reminderFrequency = ReminderFrequency.CHOSEN_DAYS,
            reminderDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            sameTimeEveryDay = false,
            dayTimes = mapOf(DayOfWeek.FRIDAY to LocalTime.of(19, 30)),
        )
        val p = BackupPayload(now, emptyList(), s)
        val back = roundTrip(p).settings
        assertEquals(s.reminderFrequency, back.reminderFrequency)
        assertEquals(s.reminderDays, back.reminderDays)
        assertEquals(false, back.sameTimeEveryDay)
        assertEquals(s.dayTimes, back.dayTimes)
        // A 1.5.0 backup has none of these keys: weekly on its one day.
        val json = String(BackupCodec.encode(p))
        val old = Regex(",\"(reminderFrequency|reminderDays|sameTimeEveryDay|dayTimes)\":(\\[[^]]*]|\\{[^}]*}|\"[^\"]*\"|true|false)")
            .replace(json, "")
        assertFalse(old.contains("reminderFrequency"))
        val restored = BackupCodec.decode(old.toByteArray(), now).settings
        assertEquals(ReminderFrequency.WEEKLY, restored.reminderFrequency)
        assertEquals(setOf(DayOfWeek.TUESDAY), restored.reminderDays)
        assertEquals(true, restored.sameTimeEveryDay)
    }

    private val med = MedicationWithTimes(
        Medication(id = 4, name = "Medicine", unitsPerBox = 20, stock = 13, reorderDays = 7, createdAt = 10, updatedAt = 20),
        listOf(MedicationTime(minuteOfDay = 480, daysMask = DoseSlots.EVERY_DAY, units = 2)),
    )
    private val dose = DoseLog(medicationId = 4, scheduledAt = 1_000, at = 1_060, zoneId = "Europe/Rome", status = DoseStatus.TAKEN, units = 2)

    @Test
    fun medicationsAndDosesTravelWithTheBackup() {
        val p = BackupPayload(now, emptyList(), settings, listOf(med), listOf(dose, dose.copy(scheduledAt = null, status = DoseStatus.SKIPPED, units = 0)))
        val back = roundTrip(p)
        assertEquals(listOf(med.medication), back.medications.map { it.medication })
        assertEquals(med.times.map { it.copy(id = 0, medicationId = 0) }, back.medications.single().times)
        assertEquals(p.doseLogs, back.doseLogs)
    }

    @Test
    fun olderBackupsHaveNoMedications() {
        val json = String(BackupCodec.encode(BackupPayload(now, emptyList(), settings)))
            .replace("\"payloadVersion\":4", "\"payloadVersion\":3")
            .replace(",\"medications\":[]", "")
            .replace(",\"doseLogs\":[]", "")
        assertFalse(json.contains("medications"))
        val back = BackupCodec.decode(json.toByteArray(), now)
        assertEquals(emptyList<MedicationWithTimes>(), back.medications)
        assertEquals(emptyList<DoseLog>(), back.doseLogs)
    }

    @Test
    fun doseReminderSettingsTravelAndOlderBackupsGetDefaults() {
        val custom = settings.copy(doseReminders = false, doseShowNames = true)
        val back = roundTrip(BackupPayload(now, emptyList(), custom)).settings
        assertEquals(false, back.doseReminders)
        assertEquals(true, back.doseShowNames)
        val older = String(BackupCodec.encode(BackupPayload(now, emptyList(), custom)))
            .replace(",\"doseReminders\":false", "")
            .replace(",\"doseShowNames\":true", "")
        assertFalse(older.contains("dose"+"Reminders"))
        val old = BackupCodec.decode(older.toByteArray(), now).settings
        assertEquals(true, old.doseReminders)
        assertEquals(false, old.doseShowNames)
    }

    @Test
    fun stockViewTravelsAndOlderBackupsShowTheList() {
        val custom = settings.copy(stockView = StockView.SHELF)
        assertEquals(StockView.SHELF, roundTrip(BackupPayload(now, emptyList(), custom)).settings.stockView)
        val older = String(BackupCodec.encode(BackupPayload(now, emptyList(), custom)))
            .replace(",\"stockView\":\"SHELF\"", "")
        assertFalse(older.contains("stock"+"View"))
        assertEquals(StockView.LIST, BackupCodec.decode(older.toByteArray(), now).settings.stockView)
    }

    @Test
    fun implausibleMedicationsOrDosesAreRejected() {
        fun reason(p: BackupPayload) = assertThrows(BackupException::class.java) {
            BackupCodec.decode(BackupCodec.encode(p), now)
        }.reason
        val bad = BackupException.Reason.INVALID_CONTENT
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med.copy(medication = med.medication.copy(name = " "))))))
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med.copy(medication = med.medication.copy(stock = -1))))))
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med.copy(times = listOf(med.times[0].copy(daysMask = 0)))))))
        // Two medications with the same id, or a dose of a medication that isn't there.
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med, med))))
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med), listOf(dose.copy(medicationId = 5)))))
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med), listOf(dose.copy(at = now + 2 * 86_400_000L)))))
        assertEquals(bad, reason(BackupPayload(now, emptyList(), settings, listOf(med), listOf(dose.copy(units = 21)))))
    }
}
