package dev.spike.desalute.export

import dev.spike.desalute.data.GlucoseContext
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartsTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun day(d: Int) = ZonedDateTime.of(2026, 11, d, 7, 30, 0, 0, zone)
    private fun row(
        d: Int,
        glucose: Int? = null,
        context: GlucoseContext? = if (glucose != null) GlucoseContext.FASTING else null,
        sys: Int? = null,
        dia: Int? = null,
        pulse: Int? = null,
        grams: Int? = null,
    ) = ReportRow.EntryRow(day(d), glucose, context, sys, dia, pulse, null, grams)

    @Test
    fun onlyMeasurementsWithReadingsGetAChart() {
        val charts = Charts.build(listOf(row(1, grams = 77_500), row(8, grams = 77_100)))
        assertEquals(listOf(ChartKind.WEIGHT), charts.map { it.kind })
        val w = charts.single()
        assertEquals(listOf(77.5, 77.1), w.series.single().points.map { it.value })
        assertEquals(2, w.count)
        assertEquals(77.1, w.lowest, 1e-9)
        assertEquals(77.5, w.highest, 1e-9)
    }

    @Test
    fun noReadingsNoCharts() {
        assertEquals(emptyList<Chart>(), Charts.build(emptyList()))
    }

    @Test
    fun pointsAreInTimeOrderAndTheSpanCoversThem() {
        val charts = Charts.build(listOf(row(9, pulse = 70, sys = 120, dia = 80), row(2, pulse = 66, sys = 118, dia = 76)))
        val pulse = charts.first { it.kind == ChartKind.PULSE }
        assertEquals(listOf(66.0, 70.0), pulse.series.single().points.map { it.value })
        assertEquals(day(2).toInstant().toEpochMilli(), pulse.from)
        assertEquals(day(9).toInstant().toEpochMilli(), pulse.to)
    }

    @Test
    fun bloodPressureHasTwoLinesButCountsReadingsOnce() {
        val p = Charts.build(listOf(row(1, sys = 120, dia = 80, pulse = 60), row(2, sys = 130, dia = 85, pulse = 62)))
            .first { it.kind == ChartKind.PRESSURE }
        assertEquals(listOf(SeriesRole.SYSTOLIC, SeriesRole.DIASTOLIC), p.series.map { it.role })
        assertEquals(2, p.count)
        assertTrue(p.yMin <= 80.0 && p.yMax >= 130.0)
    }

    @Test
    fun fastingGlucoseIsALineOtherReadingsAreDots() {
        val g = Charts.build(
            listOf(row(1, glucose = 95), row(2, glucose = 140, context = GlucoseContext.POST_MEAL), row(3, glucose = 98)),
        ).single()
        val fasting = g.series.first { it.role == SeriesRole.FASTING_GLUCOSE }
        val other = g.series.first { it.role == SeriesRole.OTHER_GLUCOSE }
        assertTrue(fasting.joined)
        assertFalse(other.joined)
        assertEquals(listOf(95.0, 98.0), fasting.points.map { it.value })
        assertEquals(listOf(140.0), other.points.map { it.value })
        assertEquals(3, g.count)
    }

    @Test
    fun glucoseWithOnlyOtherReadingsKeepsJustThoseDots() {
        val g = Charts.build(listOf(row(1, glucose = 120, context = GlucoseContext.BEDTIME))).single()
        assertEquals(listOf(SeriesRole.OTHER_GLUCOSE), g.series.map { it.role })
    }

    @Test
    fun ticksAreRoundAndCoverTheValues() {
        assertEquals(listOf(60.0, 80.0, 100.0, 120.0, 140.0), Charts.niceTicks(66.0, 131.0))
        val weight = Charts.niceTicks(76.8, 78.1)
        assertTrue(weight.first() <= 76.8 && weight.last() >= 78.1)
        assertEquals(listOf(76.5, 77.0, 77.5, 78.0, 78.5), weight)
    }

    @Test
    fun aSingleValueGetsASpanAroundIt() {
        val t = Charts.niceTicks(95.0, 95.0)
        assertTrue(t.first() < 95.0 && t.last() > 95.0)
        assertTrue(t.size in 3..7)
    }

    @Test
    fun tickValuesHaveNoFloatingPointNoise() {
        for (v in Charts.niceTicks(0.1, 0.7)) assertEquals(v, Math.round(v * 1000) / 1000.0, 0.0)
    }
}
