package dev.spike.desalute.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.export.Chart
import dev.spike.desalute.export.ChartLabels
import dev.spike.desalute.export.ChartPainter
import dev.spike.desalute.export.ChartStyle
import dev.spike.desalute.export.RangePreset
import dev.spike.desalute.export.SeriesRole
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.dateFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle

private fun RangePreset.labelRes() = when (this) {
    RangePreset.LAST_3_MONTHS -> R.string.export_range_3_months
    RangePreset.LAST_YEAR -> R.string.export_range_year
    RangePreset.ALL, RangePreset.CUSTOM -> R.string.export_range_all
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartsScreen(viewModel: ChartsViewModel, onOpenExport: () -> Unit, onBack: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.charts_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in listOf(RangePreset.LAST_3_MONTHS, RangePreset.LAST_YEAR, RangePreset.ALL)) {
                        FilterChip(selected = selected == p, onClick = { viewModel.select(p) }, label = { Text(stringResource(p.labelRes())) })
                    }
                }
            }
            val charts = ui?.charts
            if (charts != null && charts.isEmpty()) {
                item { Text(stringResource(R.string.charts_empty), Modifier.padding(vertical = 16.dp)) }
            }
            items(charts.orEmpty(), key = { it.kind }) { chart -> ChartCard(chart) }
            item {
                Text(
                    stringResource(R.string.charts_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                OutlinedButton(onClick = onOpenExport, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.charts_to_pdf))
                }
            }
        }
    }
}

@Composable
private fun ChartCard(chart: Chart) {
    val locale = currentLocale()
    val dates = dateFormatter(FormatStyle.SHORT)
    val zone = ZoneId.systemDefault()
    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(dates)
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val painter = remember(colors, density) {
        with(density) {
            ChartPainter(
                ChartStyle(
                    text = colors.onSurfaceVariant.toArgb(),
                    grid = colors.outlineVariant.toArgb(),
                    colors = mapOf(
                        SeriesRole.FASTING_GLUCOSE to colors.primary.toArgb(),
                        SeriesRole.OTHER_GLUCOSE to colors.tertiary.toArgb(),
                        SeriesRole.SYSTOLIC to colors.primary.toArgb(),
                        SeriesRole.DIASTOLIC to colors.tertiary.toArgb(),
                        SeriesRole.PULSE to colors.secondary.toArgb(),
                        SeriesRole.WEIGHT to colors.primary.toArgb(),
                    ),
                    textSize = 11.dp.toPx(),
                    line = 2.dp.toPx(),
                    dot = 3.dp.toPx(),
                ),
            )
        }
    }
    val title = stringResource(ChartLabels.title(chart.kind))
    val caption = stringResource(
        R.string.chart_caption,
        pluralStringResource(R.plurals.chart_readings, chart.count, chart.count),
        date(chart.from),
        date(chart.to),
    )
    val legend = chart.series.map { it to stringResource(ChartLabels.legend(it.role)) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ChartLabels.needsLegend(chart)) {
                Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                    drawIntoCanvas { c ->
                        var x = 0f
                        for ((s, label) in legend) {
                            x += painter.drawLegendItem(c.nativeCanvas, s.role, s.joined, label, x, size.height * 0.75f)
                        }
                    }
                }
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .padding(top = 8.dp)
                    .semantics { contentDescription = "$title. $caption" },
            ) {
                drawIntoCanvas { c ->
                    painter.draw(
                        c.nativeCanvas,
                        chart,
                        0f,
                        0f,
                        size.width,
                        size.height,
                        formatValue = { ChartLabels.value(chart.kind, it, locale) },
                        formatDate = ::date,
                    )
                }
            }
        }
    }
}
