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
}
