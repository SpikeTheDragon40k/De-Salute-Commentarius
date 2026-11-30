package dev.spike.desalute.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One measurement session. Blood pressure and pulse are measured together, so they are either all
 * present or all null; glucose values live in [GlucoseReading]. An entry has at least one of
 * glucose, blood pressure or weight.
 */
@Entity(tableName = "entries", indices = [Index("measuredAt")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch milliseconds, UTC. */
    val measuredAt: Long,
    /** Time zone at the moment of entry, for correct display after travel. */
    val zoneId: String,
    /** mmHg; null when only glucose was measured. */
    val systolic: Int?,
    /** mmHg */
    val diastolic: Int?,
    /** bpm */
    val pulse: Int?,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Body weight in grams, always a multiple of 100 (shown as kg with one decimal); schema v3. */
    @ColumnInfo(defaultValue = "NULL") val weightGrams: Int? = null,
)

/** When a glucose value was measured relative to meals. Stored by name: never rename a constant. */
enum class GlucoseContext { FASTING, PRE_MEAL, POST_MEAL, BEDTIME, OTHER }

@Entity(
    tableName = "glucose_readings",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = Entry::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entryId")],
)
data class GlucoseReading(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long = 0,
    val context: GlucoseContext,
    /** mg/dL */
    val valueMgDl: Int,
    /** Epoch milliseconds, UTC; null means the same time as the entry. */
    @ColumnInfo(defaultValue = "NULL") val measuredAt: Long? = null,
)
