package dev.spike.desalute.ui.theme

import java.time.LocalDate
import java.time.Month

object RomanDays {
    /** 15 March: the Ides of March. */
    fun isIdesOfMarch(date: LocalDate): Boolean = date.month == Month.MARCH && date.dayOfMonth == 15
}
