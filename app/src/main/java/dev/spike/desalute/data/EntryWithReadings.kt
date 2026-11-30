package dev.spike.desalute.data

import androidx.room.Embedded
import androidx.room.Relation

data class EntryWithReadings(
    @Embedded val entry: Entry,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val readings: List<GlucoseReading>,
) {
    val fastingGlucose: GlucoseReading?
        get() = readings.firstOrNull { it.context == GlucoseContext.FASTING }

    /** The reading the entry form shows and edits (v1 UI: at most one per entry). */
    val glucose: GlucoseReading?
        get() = fastingGlucose ?: readings.firstOrNull()

    val hasBloodPressure: Boolean get() = entry.systolic != null

    val hasWeight: Boolean get() = entry.weightGrams != null

    /** Covers its week for the weekly habit: fasting glucose, blood pressure and weight. */
    val isComplete: Boolean get() = fastingGlucose != null && hasBloodPressure && hasWeight
}
