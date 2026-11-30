package dev.spike.desalute.ui.components

import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * Date, time and weekday formatting for the app's languages. Java has no locale data for Latin,
 * so Latin gets its own month and day abbreviations (locale data, like CLDR's, not UI strings).
 */
object LocalizedDates {
    private val LATIN_MONTHS = listOf(
        "Ian.", "Feb.", "Mart.", "Apr.", "Mai.", "Iun.", "Iul.", "Aug.", "Sept.", "Oct.", "Nov.", "Dec.",
    )
    private val LATIN_DAYS = listOf("Lun.", "Mart.", "Merc.", "Iov.", "Ven.", "Sat.", "Sol.")

    fun isLatin(locale: Locale) = locale.language == "la"

    fun date(locale: Locale, style: FormatStyle = FormatStyle.MEDIUM): DateTimeFormatter {
        if (!isLatin(locale)) return DateTimeFormatter.ofLocalizedDate(style).withLocale(locale)
        if (style == FormatStyle.SHORT) return DateTimeFormatter.ofPattern("dd/MM/yy")
        return DateTimeFormatterBuilder()
            .appendValue(ChronoField.DAY_OF_MONTH)
            .appendLiteral(' ')
            .appendText(ChronoField.MONTH_OF_YEAR, LATIN_MONTHS.withIndex().associate { (i, m) -> (i + 1).toLong() to m })
            .appendLiteral(' ')
            .appendValue(ChronoField.YEAR)
            .toFormatter(Locale.ROOT)
    }

    fun time(locale: Locale): DateTimeFormatter =
        if (isLatin(locale)) DateTimeFormatter.ofPattern("HH:mm") else DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    fun dayShort(day: DayOfWeek, locale: Locale): String =
        if (isLatin(locale)) LATIN_DAYS[day.value - 1] else day.getDisplayName(TextStyle.SHORT, locale)
}
