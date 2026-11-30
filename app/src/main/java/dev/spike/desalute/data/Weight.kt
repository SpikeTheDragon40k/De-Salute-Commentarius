package dev.spike.desalute.data

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Body weight in kilograms with one decimal, stored as whole grams (a multiple of 100). */
object Weight {
    /** Plausible input range, in kg. */
    val RANGE_KG = 20..350

    private val pattern = Regex("^\\d{1,3}([.,]\\d)?$")

    /** "72", "72.4" or "72,4" (comma or point) to grams; null if it isn't such a number. */
    fun parseGrams(text: String): Int? {
        val t = text.trim()
        if (!pattern.matches(t)) return null
        return BigDecimal(t.replace(',', '.')).movePointRight(3).intValueExact()
    }

    /** Grams as kg with exactly one decimal, in the given locale's style: 72,4 or 72.4. */
    fun format(grams: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
            isGroupingUsed = false
        }.format(grams / 1000.0)
}
