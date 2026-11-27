package dev.spike.desalute.ui.theme

object RomanNumerals {
    private val values = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
    private val symbols = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")

    /** 1..3999 in Roman numerals; anything else as plain digits. */
    fun of(n: Int): String {
        if (n !in 1..3999) return n.toString()
        var rest = n
        val sb = StringBuilder()
        for (i in values.indices) {
            while (rest >= values[i]) {
                sb.append(symbols[i])
                rest -= values[i]
            }
        }
        return sb.toString()
    }
}
