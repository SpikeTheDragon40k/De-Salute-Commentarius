package dev.spike.desalute.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Colours and sizes for [ChartPainter], in the target's units (pixels on screen, points in the PDF). */
data class ChartStyle(
    val text: Int,
    val grid: Int,
    val colors: Map<SeriesRole, Int>,
    val textSize: Float,
    val line: Float,
    val dot: Float,
)

/**
 * Draws a [Chart] on a platform Canvas: the app hands it Compose's underlying canvas, the PDF its
 * page, so both look the same. Grid lines only mark round values; nothing is coloured as good or bad.
 */
class ChartPainter(private val look: ChartStyle) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.text; textSize = look.textSize }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.grid; strokeWidth = look.line * 0.5f }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = look.line
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = look.line }

    fun colorOf(role: SeriesRole): Int = look.colors[role] ?: look.text

    fun draw(
        c: Canvas,
        chart: Chart,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        formatValue: (Double) -> String,
        formatDate: (Long) -> String,
    ) {
        val labels = chart.ticks.map(formatValue)
        val axisWidth = labels.maxOf { textPaint.measureText(it) } + look.textSize * 0.6f
        val plotLeft = left + axisWidth
        val plotRight = left + width - look.dot * 2
        val plotTop = top + look.textSize * 0.5f
        val plotBottom = top + height - look.textSize * 1.8f
        val span = (chart.yMax - chart.yMin).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (plotBottom - (v - chart.yMin) / span * (plotBottom - plotTop)).toFloat()
        val time = (chart.to - chart.from).toFloat()
        fun x(at: Long) = if (time <= 0f) (plotLeft + plotRight) / 2 else plotLeft + (at - chart.from) / time * (plotRight - plotLeft)

        // Value axis: a faint line and a label at each round value.
        chart.ticks.forEachIndexed { i, v ->
            val ty = y(v)
            c.drawLine(plotLeft, ty, plotRight, ty, gridPaint)
            c.drawText(labels[i], plotLeft - look.textSize * 0.4f - textPaint.measureText(labels[i]), ty + look.textSize * 0.35f, textPaint)
        }
        // Time axis: first and last day, and the middle one when there is room.
        val dateY = plotBottom + look.textSize * 1.4f
        if (time <= 0f) {
            val d = formatDate(chart.from)
            c.drawText(d, (plotLeft + plotRight - textPaint.measureText(d)) / 2, dateY, textPaint)
        } else {
            val first = formatDate(chart.from)
            val last = formatDate(chart.to)
            c.drawText(first, plotLeft, dateY, textPaint)
            c.drawText(last, plotRight - textPaint.measureText(last), dateY, textPaint)
            val middle = formatDate(chart.from + (chart.to - chart.from) / 2)
            val mw = textPaint.measureText(middle)
            val room = plotRight - plotLeft - textPaint.measureText(first) - textPaint.measureText(last)
            if (room > mw * 2) c.drawText(middle, (plotLeft + plotRight - mw) / 2, dateY, textPaint)
        }
        // Lines first, then the dots on top of them.
        for (s in chart.series) {
            val color = colorOf(s.role)
            if (s.joined && s.points.size > 1) {
                val path = Path()
                s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.at), y(p.value)) else path.lineTo(x(p.at), y(p.value)) }
                linePaint.color = color
                c.drawPath(path, linePaint)
            }
        }
        for (s in chart.series) {
            val color = colorOf(s.role)
            val r = if (s.points.size > 60 && s.joined) look.dot * 0.6f else look.dot
            for (p in s.points) {
                if (s.joined) {
                    dotPaint.color = color
                    c.drawCircle(x(p.at), y(p.value), r, dotPaint)
                } else {
                    // Readings outside the line are open rings, so the two kinds stay apart.
                    ringPaint.color = color
                    c.drawCircle(x(p.at), y(p.value), r, ringPaint)
                }
            }
        }
    }

    /** A legend entry: a short line or ring in the series colour, then its name. Returns the width used. */
    fun drawLegendItem(c: Canvas, role: SeriesRole, joined: Boolean, label: String, x: Float, baseline: Float): Float {
        val color = colorOf(role)
        val cy = baseline - look.textSize * 0.35f
        val mark = look.textSize * 1.2f
        if (joined) {
            linePaint.color = color
            c.drawLine(x, cy, x + mark, cy, linePaint)
            dotPaint.color = color
            c.drawCircle(x + mark / 2, cy, look.dot, dotPaint)
        } else {
            ringPaint.color = color
            c.drawCircle(x + mark / 2, cy, look.dot, ringPaint)
        }
        c.drawText(label, x + mark + look.textSize * 0.4f, baseline, textPaint)
        return mark + look.textSize * 0.4f + textPaint.measureText(label) + look.textSize
    }
}
