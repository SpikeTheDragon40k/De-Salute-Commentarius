package dev.spike.desalute.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * A medication the user takes, as they describe it: the app never suggests doses or checks
 * anything. Stock is counted in "units" (pills, sachets, puffs…), whatever one dose is made of.
 * Schema v4.
 */
@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Units in one box, added to [stock] by "Add a box". */
    val unitsPerBox: Int,
    /** Units left now; never negative. */
    val stock: Int,
    /** Warn when the stock lasts this many days or fewer; 0 turns the warning off. */
    val reorderDays: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * One scheduled time of a medication: [units] at [minuteOfDay] on the days in [daysMask]
 * (bit 0 = Monday … bit 6 = Sunday, like [java.time.DayOfWeek.ordinal]).
 */
@Entity(
    tableName = "medication_times",
    foreignKeys = [
        ForeignKey(
            entity = Medication::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("medicationId")],
)
data class MedicationTime(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long = 0,
    val minuteOfDay: Int,
    val daysMask: Int,
    val units: Int,
)

/** Stored by name: never rename a constant. */
enum class DoseStatus { TAKEN, SKIPPED }

/**
 * What happened to one dose. A scheduled dose has [scheduledAt] (the slot it answers); a dose
 * taken outside the schedule ("as needed") has none. [at] is when it was taken or skipped.
 */
@Entity(
    tableName = "dose_logs",
    foreignKeys = [
        ForeignKey(
            entity = Medication::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("medicationId"), Index("at")],
)
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    /** Epoch milliseconds of the scheduled slot, or null for a dose outside the schedule. */
    val scheduledAt: Long?,
    /** Epoch milliseconds when it was taken or skipped. */
    val at: Long,
    val zoneId: String,
    val status: DoseStatus,
    /** Units taken; 0 when skipped. */
    val units: Int,
)

data class MedicationWithTimes(
    @Embedded val medication: Medication,
    @Relation(parentColumn = "id", entityColumn = "medicationId")
    val times: List<MedicationTime>,
)
