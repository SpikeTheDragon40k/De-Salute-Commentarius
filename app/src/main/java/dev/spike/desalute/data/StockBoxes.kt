package dev.spike.desalute.data

/**
 * How a medication's stock looks as boxes: [full] unopened boxes and, when [openUnits] > 0, one
 * open box holding that many of [unitsPerBox]. Only a picture of the count the user keeps.
 */
data class StockBoxes(val full: Int, val openUnits: Int, val unitsPerBox: Int) {
    val hasOpen: Boolean get() = openUnits > 0
    val total: Int get() = full + if (hasOpen) 1 else 0

    companion object {
        fun of(m: Medication): StockBoxes = of(m.stock, m.unitsPerBox)

        fun of(stock: Int, unitsPerBox: Int): StockBoxes {
            val s = stock.coerceAtLeast(0)
            val per = unitsPerBox.coerceAtLeast(1)
            return StockBoxes(full = s / per, openUnits = s % per, unitsPerBox = per)
        }
    }
}
