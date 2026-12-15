package dev.spike.desalute.export

import dev.spike.desalute.data.Weight
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * RFC 4180 CSV with a fixed English header, ISO 8601 dates and a UTF-8 BOM (so Excel detects the
 * encoding). Empty cells mean "not measured"; glucose_context is fasting, pre_meal, post_meal, bedtime
 * or other. Missed weeks are not rows in the CSV: it is for spreadsheets, not reading.
 */
object CsvWriter {
    const val HEADER = "date,glucose_mg_dl,glucose_context,systolic_mmhg,diastolic_mmhg,pulse_bpm,weight_kg,note"
    private val BOM = Char(0xFEFF).toString()

    /** Semicolon for an Italian UI, so Excel in an Italian locale splits the columns. */
    fun delimiterFor(languageTag: String): Char = if (languageTag.startsWith("it")) ';' else ','

    fun write(entries: List<ReportRow.EntryRow>, delimiter: Char): String {
        val sb = StringBuilder(BOM)
        sb.append(HEADER.replace(',', delimiter)).append("\r\n")
        for (e in entries) {
            val fields = listOf(
                e.at.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                e.glucose?.toString().orEmpty(),
                e.glucoseContext?.name?.lowercase().orEmpty(),
                e.systolic?.toString().orEmpty(),
                e.diastolic?.toString().orEmpty(),
                e.pulse?.toString().orEmpty(),
                // Decimal comma with the semicolon (Italian) layout, so Excel reads it as a number.
                e.weightGrams?.let { Weight.format(it, if (delimiter == ';') Locale.ITALIAN else Locale.ROOT) }.orEmpty(),
                text(e.note.orEmpty()),
            )
            fields.joinTo(sb, delimiter.toString()) { field(it, delimiter) }
            sb.append("\r\n")
        }
        return sb.toString()
    }

    const val DOSE_HEADER = "scheduled_at,recorded_at,medication,status,units"

    /** The dose history as its own file: scheduled_at is empty for a dose taken as needed. */
    fun writeDoses(rows: List<DoseRow>, delimiter: Char): String {
        val sb = StringBuilder(BOM)
        sb.append(DOSE_HEADER.replace(',', delimiter)).append("\r\n")
        for (r in rows) {
            val fields = listOf(
                r.scheduledAt?.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME).orEmpty(),
                r.recordedAt?.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME).orEmpty(),
                text(r.medication),
                r.status.name.lowercase(),
                r.units.toString(),
            )
            fields.joinTo(sb, delimiter.toString()) { field(it, delimiter) }
            sb.append("\r\n")
        }
        return sb.toString()
    }

    /** Neutralises text a spreadsheet would run as a formula (CSV injection). */
    internal fun text(value: String): String =
        if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value

    internal fun field(value: String, delimiter: Char): String {
        val needsQuotes = value.any { it == delimiter || it == '"' || it == '\n' || it == '\r' } ||
            value.startsWith(' ') || value.endsWith(' ')
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }
}
