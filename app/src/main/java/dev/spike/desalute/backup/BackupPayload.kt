package dev.spike.desalute.backup

import dev.spike.desalute.data.AppLanguage
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.AutoLockTimeout
import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryValidator
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import dev.spike.desalute.data.ReminderFrequency
import dev.spike.desalute.data.StockView
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.data.Completeness
import dev.spike.desalute.data.DoseLog
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.Medication
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationValidator
import dev.spike.desalute.data.MedicationWithTimes
import dev.spike.desalute.data.Weight
import dev.spike.desalute.ui.theme.ThemeOption
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

/** What a backup holds: every entry with its readings, plus the user's preferences. */
data class BackupPayload(
    val createdAt: Long,
    val entries: List<EntryWithReadings>,
    /** Preferences to restore; first-run flags and the last-backup date are device-specific. */
    val settings: AppSettings,
    /** Medications with their times; payload v4. Older backups have none. */
    val medications: List<MedicationWithTimes> = emptyList(),
    /** Doses taken or skipped, linked to [medications] by id; payload v4. */
    val doseLogs: List<DoseLog> = emptyList(),
)

/**
 * JSON form of [BackupPayload]. Reading validates everything with the same plausibility rules as
 * the entry form, so a restored diary can only contain what the app itself could have saved.
 */
object BackupCodec {
    /**
     * 2: blood pressure and pulse may be null, glucose readings of any type.
     * 3: optional weightGrams. Versions 1 and 2 still read (no weight).
     * 4: medications and dose logs. Older versions read with none.
     */
    const val PAYLOAD_VERSION = 4L
    private const val MAX_MEDICATIONS = 500
    private const val MAX_DOSE_LOGS = 500_000
    private const val MAX_READINGS_PER_ENTRY = 20

    fun encode(p: BackupPayload): ByteArray = Json.write(
        mapOf(
            "app" to "De Salute Commentarius",
            "payloadVersion" to PAYLOAD_VERSION,
            "createdAt" to p.createdAt,
            "entries" to p.entries.map { item ->
                val e = item.entry
                mapOf(
                    "measuredAt" to e.measuredAt,
                    "zoneId" to e.zoneId,
                    "systolic" to e.systolic,
                    "diastolic" to e.diastolic,
                    "pulse" to e.pulse,
                    "note" to e.note,
                    "weightGrams" to e.weightGrams,
                    "createdAt" to e.createdAt,
                    "updatedAt" to e.updatedAt,
                    "glucose" to item.readings.map { r ->
                        mapOf("context" to r.context.name, "valueMgDl" to r.valueMgDl, "measuredAt" to r.measuredAt)
                    },
                )
            },
            "settings" to p.settings.let { s ->
                mapOf(
                    "reminderEnabled" to s.reminderEnabled,
                    "reminderDay" to s.reminderDay.name,
                    "reminderMinuteOfDay" to s.reminderTime.toSecondOfDay() / 60,
                    "language" to s.language.name,
                    "theme" to s.theme.name,
                    "romanusUnlocked" to s.romanusUnlocked,
                    "latinUnlocked" to s.latinUnlocked,
                    "reminderFrequency" to s.reminderFrequency.name,
                    "reminderDays" to s.reminderDays.sorted().map { it.name },
                    "sameTimeEveryDay" to s.sameTimeEveryDay,
                    "requiredMeasures" to s.requiredMeasures.sorted().map { it.name },
                    "dayTimes" to s.dayTimes.entries.sortedBy { it.key }
                        .associate { (day, time) -> day.name to (time.toSecondOfDay() / 60).toLong() },
                    "autoLock" to s.autoLock.name,
                    "pdfName" to s.pdfName,
                    "doseReminders" to s.doseReminders,
                    "doseShowNames" to s.doseShowNames,
                    "stockView" to s.stockView.name,
                )
            },
            "medications" to p.medications.map { item ->
                val m = item.medication
                mapOf(
                    "id" to m.id,
                    "name" to m.name,
                    "unitsPerBox" to m.unitsPerBox,
                    "stock" to m.stock,
                    "reorderDays" to m.reorderDays,
                    "createdAt" to m.createdAt,
                    "updatedAt" to m.updatedAt,
                    "times" to item.times.sortedBy { it.minuteOfDay }.map { t ->
                        mapOf("minuteOfDay" to t.minuteOfDay, "daysMask" to t.daysMask, "units" to t.units)
                    },
                )
            },
            "doseLogs" to p.doseLogs.map { l ->
                mapOf(
                    "medicationId" to l.medicationId,
                    "scheduledAt" to l.scheduledAt,
                    "at" to l.at,
                    "zoneId" to l.zoneId,
                    "status" to l.status.name,
                    "units" to l.units,
                )
            },
        ),
    ).toByteArray(Charsets.UTF_8)

    /** @throws BackupException with [BackupException.Reason.INVALID_CONTENT] on anything unexpected. */
    fun decode(bytes: ByteArray, nowMillis: Long): BackupPayload = try {
        decodeUnchecked(bytes, nowMillis)
    } catch (e: BackupException) {
        throw e
    } catch (e: Exception) {
        // Json.ParseException, ClassCastException, NullPointerException, DateTimeException, ...
        throw BackupException(BackupException.Reason.INVALID_CONTENT, e)
    }

    private fun invalid(): Nothing = throw BackupException(BackupException.Reason.INVALID_CONTENT)

    private fun Map<*, *>.long(key: String): Long = this[key] as? Long ?: invalid()
    private fun Map<*, *>.int(key: String): Int = long(key).also { if (it !in Int.MIN_VALUE..Int.MAX_VALUE) invalid() }.toInt()
    private fun Map<*, *>.optionalInt(key: String): Int? = when (this[key]) {
        null -> null
        else -> int(key)
    }
    private fun Map<*, *>.string(key: String): String = this[key] as? String ?: invalid()
    private fun Map<*, *>.bool(key: String): Boolean = this[key] as? Boolean ?: invalid()

    private fun decodeUnchecked(bytes: ByteArray, nowMillis: Long): BackupPayload {
        val root = Json.parse(bytes.toString(Charsets.UTF_8)) as? Map<*, *> ?: invalid()
        val version = root.long("payloadVersion")
        if (version > PAYLOAD_VERSION) throw BackupException(BackupException.Reason.UNSUPPORTED_VERSION)
        // A day of slack for a backup made on a phone whose clock was slightly ahead.
        val latest = nowMillis + 24 * 3_600_000L

        val entries = (root["entries"] as? List<*> ?: invalid()).map { raw ->
            val m = raw as? Map<*, *> ?: invalid()
            val measuredAt = m.long("measuredAt")
            if (measuredAt > latest || measuredAt < 0) invalid()
            val zoneId = m.string("zoneId")
            try {
                ZoneId.of(zoneId)
            } catch (_: DateTimeException) {
                invalid()
            }
            val systolic = m.optionalInt("systolic")
            val diastolic = m.optionalInt("diastolic")
            val pulse = m.optionalInt("pulse")
            // Blood pressure and pulse: all three or none, each plausible.
            val pressureCount = listOf(systolic, diastolic, pulse).count { it != null }
            if (pressureCount != 0 && pressureCount != 3) invalid()
            if (systolic != null && (systolic !in EntryValidator.SYSTOLIC || diastolic!! !in EntryValidator.DIASTOLIC ||
                    diastolic >= systolic || pulse!! !in EntryValidator.PULSE)
            ) {
                invalid()
            }
            val note = when (val n = m["note"]) {
                null -> null
                is String -> n.takeIf { it.length <= EntryValidator.NOTE_MAX } ?: invalid()
                else -> invalid()
            }
            val readings = (m["glucose"] as? List<*> ?: invalid()).map { r ->
                val rm = r as? Map<*, *> ?: invalid()
                val context = GlucoseContext.entries.firstOrNull { it.name == rm.string("context") } ?: invalid()
                val value = rm.int("valueMgDl")
                if (value !in EntryValidator.GLUCOSE) invalid()
                val at = when (val v = rm["measuredAt"]) {
                    null -> null
                    is Long -> v
                    else -> invalid()
                }
                GlucoseReading(context = context, valueMgDl = value, measuredAt = at)
            }
            if (readings.size > MAX_READINGS_PER_ENTRY) invalid()
            val weightGrams = m.optionalInt("weightGrams")
            if (weightGrams != null &&
                (weightGrams % 100 != 0 || weightGrams !in Weight.RANGE_KG.first * 1000..Weight.RANGE_KG.last * 1000)
            ) {
                invalid()
            }
            if (readings.isEmpty() && systolic == null && weightGrams == null) invalid() // nothing measured
            EntryWithReadings(
                Entry(
                    measuredAt = measuredAt,
                    zoneId = zoneId,
                    systolic = systolic,
                    diastolic = diastolic,
                    pulse = pulse,
                    note = note,
                    createdAt = m.long("createdAt"),
                    updatedAt = m.long("updatedAt"),
                    weightGrams = weightGrams,
                ),
                readings,
            )
        }

        val d = AppSettings()
        val s = root["settings"] as? Map<*, *> ?: invalid()
        val minute = s.int("reminderMinuteOfDay")
        if (minute !in 0 until 24 * 60) invalid()
        val settings = d.copy(
            reminderEnabled = s.bool("reminderEnabled"),
            reminderDay = DayOfWeek.entries.firstOrNull { it.name == s.string("reminderDay") } ?: d.reminderDay,
            reminderTime = LocalTime.of(minute / 60, minute % 60),
            language = AppLanguage.entries.firstOrNull { it.name == s.string("language") } ?: d.language,
            theme = ThemeOption.entries.firstOrNull { it.name == s.string("theme") } ?: d.theme,
            romanusUnlocked = s.bool("romanusUnlocked"),
            // Added in 1.5.0; older backups simply don't have it.
            latinUnlocked = s["latinUnlocked"] as? Boolean ?: false,
            // Added in 1.6.0; older backups keep the weekly reminder.
            reminderFrequency = (s["reminderFrequency"] as? String)
                ?.let { name -> ReminderFrequency.entries.firstOrNull { it.name == name } } ?: d.reminderFrequency,
            reminderDays = (s["reminderDays"] as? List<*>).orEmpty()
                .mapNotNull { name -> DayOfWeek.entries.firstOrNull { it.name == name } }.toSet()
                .ifEmpty { setOf(DayOfWeek.entries.firstOrNull { it.name == s.string("reminderDay") } ?: d.reminderDay) },
            sameTimeEveryDay = s["sameTimeEveryDay"] as? Boolean ?: true,
            // Added in 1.7.0; older backups come from apps where all three were required.
            requiredMeasures = (s["requiredMeasures"] as? List<*>)
                ?.mapNotNull { name -> RequiredMeasure.entries.firstOrNull { it.name == name } }?.toSet()
                ?: Completeness.ALL,
            dayTimes = (s["dayTimes"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
                val day = DayOfWeek.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val minute = (v as? Long)?.takeIf { it in 0 until 24 * 60 } ?: invalid()
                day to LocalTime.of((minute / 60).toInt(), (minute % 60).toInt())
            }.toMap(),
            autoLock = AutoLockTimeout.entries.firstOrNull { it.name == s.string("autoLock") } ?: d.autoLock,
            pdfName = s.string("pdfName").take(80),
            // Added in 2.0.0; older backups get the defaults (reminders on, names hidden).
            doseReminders = s["doseReminders"] as? Boolean ?: d.doseReminders,
            doseShowNames = s["doseShowNames"] as? Boolean ?: d.doseShowNames,
            stockView = StockView.entries.firstOrNull { it.name == s["stockView"] } ?: d.stockView,
        )
        val medications = (root["medications"] as? List<*>).orEmpty().map { raw ->
            val m = raw as? Map<*, *> ?: invalid()
            val times = (m["times"] as? List<*> ?: invalid()).map { r ->
                val t = r as? Map<*, *> ?: invalid()
                MedicationTime(minuteOfDay = t.int("minuteOfDay"), daysMask = t.int("daysMask"), units = t.int("units"))
            }
            val (valid, _) = MedicationValidator.validate(
                MedicationValidator.Input(
                    m.string("name"),
                    m.int("unitsPerBox").toString(),
                    m.int("stock").toString(),
                    m.int("reorderDays").toString(),
                    times,
                ),
            )
            valid ?: invalid()
            MedicationWithTimes(
                Medication(
                    id = m.long("id"),
                    name = valid.name,
                    unitsPerBox = valid.unitsPerBox,
                    stock = valid.stock,
                    reorderDays = valid.reorderDays,
                    createdAt = m.long("createdAt"),
                    updatedAt = m.long("updatedAt"),
                ),
                valid.times,
            )
        }
        if (medications.size > MAX_MEDICATIONS) invalid()
        val ids = medications.map { it.medication.id }.toSet()
        if (ids.size != medications.size) invalid()
        val doseLogs = (root["doseLogs"] as? List<*>).orEmpty().map { raw ->
            val l = raw as? Map<*, *> ?: invalid()
            val medicationId = l.long("medicationId")
            if (medicationId !in ids) invalid()
            val at = l.long("at")
            if (at > latest || at < 0) invalid()
            val scheduledAt = when (val v = l["scheduledAt"]) {
                null -> null
                is Long -> v
                else -> invalid()
            }
            val zoneId = l.string("zoneId")
            try {
                ZoneId.of(zoneId)
            } catch (_: DateTimeException) {
                invalid()
            }
            val status = DoseStatus.entries.firstOrNull { it.name == l.string("status") } ?: invalid()
            val units = l.int("units")
            if (units !in 0..MedicationValidator.UNITS_PER_DOSE.last) invalid()
            DoseLog(medicationId = medicationId, scheduledAt = scheduledAt, at = at, zoneId = zoneId, status = status, units = units)
        }
        if (doseLogs.size > MAX_DOSE_LOGS) invalid()
        return BackupPayload(
            createdAt = root.long("createdAt"),
            entries = entries,
            settings = settings,
            medications = medications,
            doseLogs = doseLogs,
        )
    }
}
