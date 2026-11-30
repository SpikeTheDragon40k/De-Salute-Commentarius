package dev.spike.desalute.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.withTranslation
import dev.spike.desalute.R
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.Weight
import dev.spike.desalute.ui.components.labelRes
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A4 report drawn with the platform PdfDocument: no third-party PDF library. */
class PdfReportWriter(private val context: Context) {
    private val locale = context.resources.configuration.locales[0]
    private val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val times = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    private val title = textPaint(18f, bold = true)
    private val body = textPaint(10f)
    private val bold = textPaint(10f, bold = true)
    private val muted = textPaint(10f).apply { color = Color.rgb(110, 110, 110) }
    private val small = textPaint(8f).apply { color = Color.rgb(110, 110, 110) }
    private val rule = Paint().apply { color = Color.rgb(200, 200, 200); strokeWidth = 0.5f }

    // Column x positions and widths, in points.
    private val colDate = MARGIN
    private val colGlucose = MARGIN + 125f
    private val colPressure = MARGIN + 215f
    private val colPulse = MARGIN + 275f
    private val colWeight = MARGIN + 312f
    private val colNote = MARGIN + 362f
    private val noteWidth = (PAGE_WIDTH - MARGIN - colNote).toInt()

    private fun textPaint(size: Float, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = Color.BLACK
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun noteLayout(note: String) =
        StaticLayout.Builder.obtain(note, 0, note.length, body, noteWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    fun write(model: ReportModel, name: String, today: LocalDate, out: OutputStream) {
        // Measure every row, then split into pages so the footer can say "page X of Y".
        val heights = model.rows.map { row ->
            when (row) {
                is ReportRow.EntryRow -> maxOf(ROW_HEIGHT, (row.note?.let { noteLayout(it).height.toFloat() } ?: 0f) + 6f)
                is ReportRow.MissedRow -> ROW_HEIGHT
            }
        }
        val pages = mutableListOf<MutableList<Int>>()
        var y = Float.MAX_VALUE
        heights.forEachIndexed { i, h ->
            val top = if (pages.isEmpty()) FIRST_TABLE_TOP else TABLE_TOP
            if (pages.isEmpty() || y + h > TABLE_BOTTOM) {
                pages += mutableListOf<Int>()
                y = top + HEADER_HEIGHT
            }
            pages.last() += i
            y += h
        }
        if (pages.isEmpty()) pages += mutableListOf<Int>()
        // The summary needs room after the last row.
        val lastY = (if (pages.size == 1) FIRST_TABLE_TOP else TABLE_TOP) + HEADER_HEIGHT +
            pages.last().sumOf { heights[it].toDouble() }.toFloat()
        val summaryOnNewPage = lastY + SUMMARY_HEIGHT > TABLE_BOTTOM
        val pageCount = pages.size + if (summaryOnNewPage) 1 else 0

        val doc = PdfDocument()
        try {
            var pageNumber = 0
            pages.forEachIndexed { index, rows ->
                pageNumber++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                val c = page.canvas
                var top = TABLE_TOP
                if (index == 0) top = drawTitle(c, model, name, today)
                var rowY = drawHeader(c, top)
                for (i in rows) {
                    drawRow(c, model.rows[i], rowY, heights[i])
                    rowY += heights[i]
                }
                if (index == pages.lastIndex && !summaryOnNewPage) drawSummary(c, model, rowY + 16f)
                drawFooter(c, pageNumber, pageCount)
                doc.finishPage(page)
            }
            if (summaryOnNewPage) {
                pageNumber++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                drawSummary(page.canvas, model, TABLE_TOP)
                drawFooter(page.canvas, pageNumber, pageCount)
                doc.finishPage(page)
            }
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    /** Returns the y where the table starts. */
    private fun drawTitle(c: Canvas, model: ReportModel, name: String, today: LocalDate): Float {
        var y = MARGIN + 18f
        c.drawText(s(R.string.app_name), MARGIN, y, title)
        y += 18f
        if (name.isNotBlank()) {
            c.drawText(name.trim(), MARGIN, y, bold)
            y += 14f
        }
        val from = model.range.from?.format(dates) ?: s(R.string.report_from_start)
        c.drawText(s(R.string.report_period, from, model.range.to.format(dates)), MARGIN, y, body)
        y += 14f
        c.drawText(s(R.string.report_generated, today.format(dates)), MARGIN, y, muted)
        return FIRST_TABLE_TOP.coerceAtLeast(y + 16f)
    }

    private fun drawHeader(c: Canvas, top: Float): Float {
        val y = top + 10f
        c.drawText(s(R.string.report_col_date), colDate, y, bold)
        c.drawText(s(R.string.report_col_glucose), colGlucose, y, bold)
        c.drawText(s(R.string.report_col_pressure), colPressure, y, bold)
        c.drawText(s(R.string.report_col_pulse), colPulse, y, bold)
        c.drawText(s(R.string.report_col_weight), colWeight, y, bold)
        c.drawText(s(R.string.report_col_note), colNote, y, bold)
        c.drawLine(MARGIN, top + HEADER_HEIGHT - 4f, PAGE_WIDTH - MARGIN, top + HEADER_HEIGHT - 4f, rule)
        return top + HEADER_HEIGHT
    }

    private fun drawRow(c: Canvas, row: ReportRow, top: Float, height: Float) {
        val baseline = top + 11f
        when (row) {
            is ReportRow.EntryRow -> {
                c.drawText("${row.at.toLocalDate().format(dates)}  ${row.at.toLocalTime().format(times)}", colDate, baseline, body)
                val glucose = row.glucose?.toString() ?: "–"
                c.drawText(glucose, colGlucose, baseline, body)
                if (row.glucose != null && row.glucoseContext != null && row.glucoseContext != GlucoseContext.FASTING) {
                    c.drawText(s(row.glucoseContext.labelRes()), colGlucose + body.measureText(glucose) + 4f, baseline, small)
                }
                val pressure = if (row.systolic != null && row.diastolic != null) {
                    s(R.string.pressure_value, row.systolic, row.diastolic)
                } else {
                    "–"
                }
                c.drawText(pressure, colPressure, baseline, body)
                c.drawText(row.pulse?.toString() ?: "–", colPulse, baseline, body)
                c.drawText(row.weightGrams?.let { Weight.format(it, locale) } ?: "–", colWeight, baseline, body)
                row.note?.takeIf { it.isNotBlank() }?.let { note ->
                    c.withTranslation(colNote, top + 2f) { noteLayout(note).draw(this) }
                }
            }
            is ReportRow.MissedRow -> {
                c.drawText(row.week.monday.format(dates), colDate, baseline, muted)
                c.drawText(s(R.string.report_no_entry, row.week.number), colGlucose, baseline, muted)
            }
        }
        c.drawLine(MARGIN, top + height - 1f, PAGE_WIDTH - MARGIN, top + height - 1f, rule)
    }

    private fun drawSummary(c: Canvas, model: ReportModel, top: Float) {
        var y = top + 10f
        c.drawText(s(R.string.report_summary_counts, model.entryCount, model.missedWeeks), MARGIN, y, bold)
        y += 14f
        val a = model.averages
        val text = if (a == null) {
            s(R.string.report_no_entries)
        } else {
            s(
                R.string.report_summary_averages,
                a.fastingGlucose?.toString() ?: "–",
                if (a.systolic != null && a.diastolic != null) s(R.string.pressure_value, a.systolic, a.diastolic) else "–",
                a.pulse?.toString() ?: "–",
                a.weightGrams?.let { Weight.format(it, locale) } ?: "–",
            )
        }
        c.drawText(text, MARGIN, y, body)
    }

    private fun drawFooter(c: Canvas, page: Int, pages: Int) {
        val y = PAGE_HEIGHT - MARGIN + 10f
        c.drawText(s(R.string.report_footer), MARGIN, y, small)
        val pageText = s(R.string.report_page, page, pages)
        c.drawText(pageText, PAGE_WIDTH - MARGIN - small.measureText(pageText), y, small)
    }

    private companion object {
        // A4 in PostScript points (1/72 inch).
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 40f
        const val TABLE_TOP = MARGIN
        const val FIRST_TABLE_TOP = 130f
        const val TABLE_BOTTOM = PAGE_HEIGHT - MARGIN - 24f
        const val HEADER_HEIGHT = 20f
        const val ROW_HEIGHT = 18f
        const val SUMMARY_HEIGHT = 50f
    }
}
