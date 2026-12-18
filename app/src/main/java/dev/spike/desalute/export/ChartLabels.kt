package dev.spike.desalute.export

import androidx.annotation.StringRes
import dev.spike.desalute.R
import java.text.NumberFormat
import java.util.Locale

/** Texts and number formats shared by the charts screen and the PDF. */
object ChartLabels {
    @StringRes
    fun title(kind: ChartKind): Int = when (kind) {
        ChartKind.GLUCOSE -> R.string.chart_glucose
        ChartKind.PRESSURE -> R.string.chart_pressure
        ChartKind.PULSE -> R.string.chart_pulse
        ChartKind.WEIGHT -> R.string.chart_weight
    }

    @StringRes
    fun legend(role: SeriesRole): Int = when (role) {
        SeriesRole.FASTING_GLUCOSE -> R.string.glucose_fasting
        SeriesRole.OTHER_GLUCOSE -> R.string.chart_other_glucose
        SeriesRole.SYSTOLIC -> R.string.chart_systolic
        SeriesRole.DIASTOLIC -> R.string.chart_diastolic
        SeriesRole.PULSE -> R.string.chart_pulse
        SeriesRole.WEIGHT -> R.string.chart_weight
    }

    /** A legend is only worth showing when a chart has more than one kind of line. */
    fun needsLegend(chart: Chart): Boolean = chart.series.size > 1 || chart.series.any { it.role == SeriesRole.OTHER_GLUCOSE }

    /** Weight with one decimal, everything else as a whole number, in the user's locale. */
    fun value(kind: ChartKind, v: Double, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = if (kind == ChartKind.WEIGHT) 1 else 0
            minimumFractionDigits = 0
        }.format(v)
}
