package dev.spike.desalute.export

import dev.spike.desalute.data.GlucoseContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** What a chart shows. Each kind is drawn the same way in the app and in the PDF. */
enum class ChartKind { GLUCOSE, PRESSURE, PULSE, WEIGHT }

/** One reading: when (epoch milliseconds) and its value in the chart's unit. */
data class ChartPoint(val at: Long, val value: Double)

/** One line of a chart. [joined] false draws dots only (readings that don't form a series). */
data class ChartSeries(val role: SeriesRole, val points: List<ChartPoint>, val joined: Boolean = true)

/** Which line it is, for the legend and the colour. Colours only tell lines apart. */
enum class SeriesRole { FASTING_GLUCOSE, OTHER_GLUCOSE, SYSTOLIC, DIASTOLIC, PULSE, WEIGHT }

/**
 * A chart ready to draw: its lines, the time span, the value axis with round [ticks], and plain
 * numbers for the caption ([count] readings, [lowest] and [highest] value). Nothing is judged.
 */
data class Chart(
    val kind: ChartKind,
    val series: List<ChartSeries>,
    val from: Long,
    val to: Long,
    val yMin: Double,
    val yMax: Double,
    val ticks: List<Double>,
    val count: Int,
    val lowest: Double,
    val highest: Double,
)

object Charts {
    /** The charts that have at least one reading in [rows] (oldest first), in a fixed order. */
    fun build(rows: List<ReportRow.EntryRow>): List<Chart> {
        fun ReportRow.EntryRow.ms() = at.toInstant().toEpochMilli()
        val sorted = rows.sortedBy { it.ms() }
        val glucose = sorted.filter { it.glucose != null }
        val pressure = sorted.filter { it.systolic != null && it.diastolic != null }
        val weight = sorted.filter { it.weightGrams != null }
        return listOfNotNull(
            chart(
                ChartKind.GLUCOSE,
                listOf(
                    ChartSeries(
                        SeriesRole.FASTING_GLUCOSE,
                        glucose.filter { it.glucoseContext == GlucoseContext.FASTING }.map { ChartPoint(it.ms(), it.glucose!!.toDouble()) },
                    ),
                    ChartSeries(
                        SeriesRole.OTHER_GLUCOSE,
                        glucose.filter { it.glucoseContext != GlucoseContext.FASTING }.map { ChartPoint(it.ms(), it.glucose!!.toDouble()) },
                        joined = false,
                    ),
                ),
            ),
            chart(
                ChartKind.PRESSURE,
                listOf(
                    ChartSeries(SeriesRole.SYSTOLIC, pressure.map { ChartPoint(it.ms(), it.systolic!!.toDouble()) }),
                    ChartSeries(SeriesRole.DIASTOLIC, pressure.map { ChartPoint(it.ms(), it.diastolic!!.toDouble()) }),
                ),
            ),
            chart(ChartKind.PULSE, listOf(ChartSeries(SeriesRole.PULSE, sorted.mapNotNull { r -> r.pulse?.let { ChartPoint(r.ms(), it.toDouble()) } }))),
            chart(ChartKind.WEIGHT, listOf(ChartSeries(SeriesRole.WEIGHT, weight.map { ChartPoint(it.ms(), it.weightGrams!! / 1000.0) }))),
        )
    }

    private fun chart(kind: ChartKind, all: List<ChartSeries>): Chart? {
        val series = all.filter { it.points.isNotEmpty() }
        val points = series.flatMap { it.points }
        if (points.isEmpty()) return null
        val lowest = points.minOf { it.value }
        val highest = points.maxOf { it.value }
        val ticks = niceTicks(lowest, highest)
        // A blood pressure reading is one reading with two values.
        val count = if (kind == ChartKind.PRESSURE) series.first().points.size else points.size
        return Chart(
            kind = kind,
            series = series,
            from = points.minOf { it.at },
            to = points.maxOf { it.at },
            yMin = ticks.first(),
            yMax = ticks.last(),
            ticks = ticks,
            count = count,
            lowest = lowest,
            highest = highest,
        )
    }

    /**
     * Round axis values (steps of 1, 2, 2.5 or 5 times a power of ten) covering [min]..[max],
     * about [target] of them. A single value gets a small span around it.
     */
    fun niceTicks(min: Double, max: Double, target: Int = 5): List<Double> {
        var lo = min
        var hi = max
        if (hi - lo < 1e-9) {
            val pad = maxOf(abs(lo) * 0.05, 1.0)
            lo -= pad
            hi += pad
        }
        val raw = (hi - lo) / (target - 1).coerceAtLeast(1)
        val magnitude = 10.0.pow(floor(log10(raw)))
        val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= raw }
        val start = floor(lo / step) * step
        val end = ceil(hi / step) * step
        val n = ((end - start) / step).toLong()
        // Rounded so 0.1 + 0.2 never shows as 0.30000000000000004.
        return (0..n).map { i -> Math.round((start + i * step) * 1e6) / 1e6 }
    }
}
