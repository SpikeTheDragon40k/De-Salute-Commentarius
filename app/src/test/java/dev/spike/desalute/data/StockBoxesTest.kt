package dev.spike.desalute.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StockBoxesTest {
    @Test
    fun fullBoxesAndOneOpenBox() {
        val b = StockBoxes.of(stock = 75, unitsPerBox = 30)
        assertEquals(2, b.full)
        assertEquals(15, b.openUnits)
        assertTrue(b.hasOpen)
        assertEquals(3, b.total)
    }

    @Test
    fun exactMultipleHasNoOpenBox() {
        val b = StockBoxes.of(stock = 60, unitsPerBox = 30)
        assertEquals(StockBoxes(2, 0, 30), b)
        assertFalse(b.hasOpen)
        assertEquals(2, b.total)
    }

    @Test
    fun lessThanOneBoxIsOnlyTheOpenOne() {
        assertEquals(StockBoxes(0, 6, 28), StockBoxes.of(6, 28))
        assertEquals(1, StockBoxes.of(6, 28).total)
    }

    @Test
    fun emptyStockHasNoBoxes() {
        assertEquals(0, StockBoxes.of(0, 30).total)
        assertEquals(0, StockBoxes.of(-3, 30).total)
    }

    @Test
    fun aBadBoxSizeNeverDividesByZero() {
        assertEquals(StockBoxes(4, 0, 1), StockBoxes.of(4, 0))
    }
}
