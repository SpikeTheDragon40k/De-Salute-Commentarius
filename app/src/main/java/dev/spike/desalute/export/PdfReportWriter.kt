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
import dev.spike.desalute.ui.components.LocalizedDates
import dev.spike.desalute.ui.components.labelRes
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A4 report drawn with the platform PdfDocument: no third-party PDF library. */
class PdfReportWriter(private val context: Context) {
    private val locale = context.resources.configuration.locales[0]
    private val dates = LocalizedDates.date(locale)
    private val times = LocalizedDates.time(locale)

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

    fun write(
        model: ReportModel,
        name: String,
        today: LocalDate,
        out: OutputStream,
        medications: List<MedicationSummary> = emptyList(),
        charts: List<Chart> = emptyList(),
    ) {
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
        val medPages = medications.chunked(MED_ROWS_PER_PAGE)
        val chartPages = if (charts.isEmpty()) 0 else 1
        val pageCount = pages.size + (if (summaryOnNewPage) 1 else 0) + chartPages + medPages.size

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
            if (chartPages > 0) {
                pageNumber++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                drawCharts(page.canvas, charts)
                drawFooter(page.canvas, pageNumber, pageCount)
                doc.finishPage(page)
            }
            for (chunk in medPages) {
                pageNumber++
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                drawMedications(page.canvas, chunk)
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

    /** Counts per medication over the period; plain numbers, no judgement. */
    private fun drawMedications(c: Canvas, rows: List<MedicationSummary>) {
        var y = TABLE_TOP + 14f
        c.drawText(s(R.string.report_meds_title), MARGIN, y, title)
        y += 10f
        val nameWidth = MED_COL_TAKEN - MARGIN - 8f
        val headerY = y + 14f
        c.drawText(s(R.string.report_meds_col_name), MARGIN, headerY, bold)
        c.drawText(s(R.string.report_meds_col_taken), MED_COL_TAKEN, headerY, bold)
        c.drawText(s(R.string.report_meds_col_skipped), MED_COL_SKIPPED, headerY, bold)
        c.drawText(s(R.string.report_meds_col_not_recorded), MED_COL_NOT_RECORDED, headerY, bold)
        c.drawText(s(R.string.report_meds_col_as_needed), MED_COL_AS_NEEDED, headerY, bold)
        y += HEADER_HEIGHT
        c.drawLine(MARGIN, y - 4f, PAGE_WIDTH - MARGIN, y - 4f, rule)
        for (m in rows) {
            val baseline = y + 11f
            c.drawText(TextUtils.ellipsize(m.name, body, nameWidth, TextUtils.TruncateAt.END).toString(), MARGIN, baseline, body)
            c.drawText(m.taken.toString(), MED_COL_TAKEN, baseline, body)
            c.drawText(m.skipped.toString(), MED_COL_SKIPPED, baseline, body)
            c.drawText(m.notRecorded.toString(), MED_COL_NOT_RECORDED, baseline, body)
            c.drawText(m.asNeeded.toString(), MED_COL_AS_NEEDED, baseline, body)
            y += ROW_HEIGHT
            c.drawLine(MARGIN, y - 1f, PAGE_WIDTH - MARGIN, y - 1f, rule)
        }
        val note = s(R.string.report_meds_note)
        StaticLayout.Builder.obtain(note, 0, note.length, muted, (PAGE_WIDTH - 2 * MARGIN).toInt()).build()
            .let { layout -> c.withTranslation(MARGIN, y + 8f) { layout.draw(this) } }
    }

    private val chartPainter = ChartPainter(
        ChartStyle(
            text = Color.rgb(90, 90, 90),
            grid = Color.rgb(215, 215, 215),
            // Muted, neutral inks that only tell the lines apart.
            colors = mapOf(
                SeriesRole.FASTING_GLUCOSE to Color.rgb(47, 79, 111),
                SeriesRole.OTHER_GLUCOSE to Color.rgb(140, 110, 60),
                SeriesRole.SYSTOLIC to Color.rgb(47, 79, 111),
                SeriesRole.DIASTOLIC to Color.rgb(140, 110, 60),
                SeriesRole.PULSE to Color.rgb(90, 80, 120),
                SeriesRole.WEIGHT to Color.rgb(47, 79, 111),
            ),
            textSize = 7.5f,
            line = 1.2f,
            dot = 1.8f,
        ),
    )

    /** One page with up to four charts, one under the other, each with its count and dates. */
    private fun drawCharts(c: Canvas, charts: List<Chart>) {
        var y = TABLE_TOP + 14f
        c.drawText(s(R.string.charts_title), MARGIN, y, title)
        y += 14f
        val block = (TABLE_BOTTOM - y) / 4f
        val zone = ZoneId.systemDefault()
        fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(dates)
        for (chart in charts) {
            var top = y + 12f
            c.drawText(s(ChartLabels.title(chart.kind)), MARGIN, top, bold)
            val count = context.resources.getQuantityString(R.plurals.chart_readings, chart.count, chart.count)
            val caption = s(R.string.chart_caption, count, date(chart.from), date(chart.to))
            c.drawText(caption, PAGE_WIDTH - MARGIN - muted.measureText(caption), top, muted)
            top += 6f
            if (ChartLabels.needsLegend(chart)) {
                var x = MARGIN
                for (series in chart.series) {
                    x += chartPainter.drawLegendItem(c, series.role, series.joined, s(ChartLabels.legend(series.role)), x, top + 10f)
                }
                top += 12f
            }
            chartPainter.draw(
                c,
                chart,
                MARGIN,
                top + 4f,
                PAGE_WIDTH - 2 * MARGIN,
                y + block - top - 10f,
                formatValue = { ChartLabels.value(chart.kind, it, locale) },
                formatDate = ::date,
            )
            y += block
        }
        val note = s(R.string.charts_notice)
        StaticLayout.Builder.obtain(note, 0, note.length, muted, (PAGE_WIDTH - 2 * MARGIN).toInt()).build()
            .let { layout -> c.withTranslation(MARGIN, y) { layout.draw(this) } }
    }

    private fun drawFooter(c: Canvas, page: Int, pages: Int) {
        val y = PAGE_HEIGHT - MARGIN + 10f
        c.drawText(s(R.string.report_footer), MARGIN, y, small)
        c.drawText(s(R.string.report_disclaimer), MARGIN, y + 10f, small)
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
        const val MED_ROWS_PER_PAGE = 35
        const val MED_COL_TAKEN = MARGIN + 250f
        const val MED_COL_SKIPPED = MARGIN + 310f
        const val MED_COL_NOT_RECORDED = MARGIN + 375f
        const val MED_COL_AS_NEEDED = MARGIN + 455f
    }
}
