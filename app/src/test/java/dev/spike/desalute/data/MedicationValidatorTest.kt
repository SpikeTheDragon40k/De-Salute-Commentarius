package dev.spike.desalute.data

import dev.spike.desalute.data.MedicationValidator.Field
import dev.spike.desalute.data.MedicationValidator.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MedicationValidatorTest {
    private val daily = MedicationTime(minuteOfDay = 480, daysMask = DoseSlots.EVERY_DAY, units = 1)
    private fun input(
        name: String = "Medicine",
        perBox: String = "20",
        stock: String = "20",
        reorder: String = "7",
        times: List<MedicationTime> = listOf(daily),
    ) = Input(name, perBox, stock, reorder, times)

    @Test
    fun acceptsATypicalMedicationAndTrimsTheName() {
        val (valid, errors) = MedicationValidator.validate(input(name = "  Medicine  "))
        assertEquals(emptySet<Field>(), errors)
        assertEquals("Medicine", valid!!.name)
        assertEquals(20, valid.unitsPerBox)
    }

    @Test
    fun noTimesMeansAsNeeded() {
        assertNotNull(MedicationValidator.validate(input(times = emptyList())).first)
    }

    @Test
    fun rejectsEachImplausibleField() {
        assertEquals(setOf(Field.NAME), MedicationValidator.validate(input(name = " ")).second)
        assertEquals(setOf(Field.NAME), MedicationValidator.validate(input(name = "x".repeat(61))).second)
        assertEquals(setOf(Field.UNITS_PER_BOX), MedicationValidator.validate(input(perBox = "0")).second)
        assertEquals(setOf(Field.STOCK), MedicationValidator.validate(input(stock = "-1")).second)
        assertEquals(setOf(Field.STOCK), MedicationValidator.validate(input(stock = "")).second)
        assertEquals(setOf(Field.REORDER_DAYS), MedicationValidator.validate(input(reorder = "61")).second)
    }

    @Test
    fun rejectsBadTimes() {
        fun errors(vararg t: MedicationTime) = MedicationValidator.validate(input(times = t.toList())).second
        assertEquals(setOf(Field.TIMES), errors(daily.copy(daysMask = 0)))
        assertEquals(setOf(Field.TIMES), errors(daily.copy(units = 0)))
        assertEquals(setOf(Field.TIMES), errors(daily.copy(units = 21)))
        assertEquals(setOf(Field.TIMES), errors(daily, daily)) // the same time twice
        assertEquals(emptySet<Field>(), errors(daily, daily.copy(minuteOfDay = 1200)))
    }
}
