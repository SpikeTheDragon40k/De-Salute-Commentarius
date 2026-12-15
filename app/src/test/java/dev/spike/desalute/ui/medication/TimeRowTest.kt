package dev.spike.desalute.ui.medication

import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.MedicationTime
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeRowTest {
    @Test
    fun everyDayIsTheFullMask() {
        val t = TimeRow(LocalTime.of(20, 30), DayOfWeek.entries.toSet(), 2).toModel()
        assertEquals(MedicationTime(minuteOfDay = 20 * 60 + 30, daysMask = DoseSlots.EVERY_DAY, units = 2), t)
    }

    @Test
    fun chosenDaysRoundTrip() {
        val row = TimeRow(LocalTime.of(7, 5), setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), 1)
        val model = row.toModel()
        assertEquals(0b100_0001, model.daysMask)
        assertEquals(row, TimeRow.of(model))
    }
}
