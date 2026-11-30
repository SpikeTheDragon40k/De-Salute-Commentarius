package dev.spike.desalute.ui.components

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.FormatStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizedDatesTest {
    private val latin = Locale.forLanguageTag("la")
    private val day = LocalDate.parse("2026-03-15")

    @Test
    fun latinDates() {
        assertEquals("15 Mart. 2026", day.format(LocalizedDates.date(latin)))
        assertEquals("30 Nov. 2026", LocalDate.parse("2026-11-30").format(LocalizedDates.date(latin)))
        assertEquals("15/03/26", day.format(LocalizedDates.date(latin, FormatStyle.SHORT)))
        assertEquals("08:05", LocalTime.of(8, 5).format(LocalizedDates.time(latin)))
    }

    @Test
    fun latinWeekdays() {
        assertEquals("Lun.", LocalizedDates.dayShort(DayOfWeek.MONDAY, latin))
        assertEquals("Iov.", LocalizedDates.dayShort(DayOfWeek.THURSDAY, latin))
        assertEquals("Sol.", LocalizedDates.dayShort(DayOfWeek.SUNDAY, latin))
    }

    @Test
    fun otherLanguagesUseTheirOwnData() {
        assertEquals("15 mar 2026", day.format(LocalizedDates.date(Locale.ITALIAN)))
        assertEquals("lun", LocalizedDates.dayShort(DayOfWeek.MONDAY, Locale.ITALIAN))
    }
}
