package dev.spike.desalute.ui.diary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.data.WeekProgress
import dev.spike.desalute.ui.settings.nameInSentence
import dev.spike.desalute.data.Weight
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.dateFormatter
import java.time.format.FormatStyle
import dev.spike.desalute.ui.components.labelRes
import dev.spike.desalute.ui.theme.LocalPalette
import dev.spike.desalute.ui.theme.Palette
import dev.spike.desalute.ui.theme.RomanNumerals

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(
    viewModel: DiaryViewModel,
    onAddEntry: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMedications: () -> Unit = {},
    onOpenLegio: () -> Unit = {},
    onOpenCharts: () -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (LocalPalette.current == Palette.ROMANUS) {
                            Icon(
                                painterResource(R.drawable.ic_laurel),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenLegio() }) },
                            )
                        }
                        Text(stringResource(R.string.diary_title))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenCharts) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chart),
                            contentDescription = stringResource(R.string.charts_title),
                        )
                    }
                    IconButton(onClick = onOpenMedications) {
                        Icon(
                            painter = painterResource(R.drawable.ic_medication),
                            contentDescription = stringResource(R.string.meds_title),
                        )
                    }
                    IconButton(onClick = onOpenExport) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = stringResource(R.string.export_title),
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.nav_settings),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddEntry) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.diary_add_entry),
                )
            }
        },
    ) { padding ->
        val current = ui ?: return@Scaffold
        if (current.rows.isEmpty()) {
            Column(Modifier.padding(padding)) {
                ThisWeekCard(current.week, current.required, onAddEntry)
                EmptyDiary(Modifier)
            }
        } else {
            DiaryTable(current.rows, padding, onOpenEntry, header = { ThisWeekCard(current.week, current.required, onAddEntry) })
        }
    }
}

@Composable
private fun EmptyDiary(modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.diary_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.diary_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

private val EditColumnWidth = 32.dp
private const val DateWeight = 1.5f

@Composable
private fun RowScope.Cell(
    text: String,
    weight: Float,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    align: TextAlign = TextAlign.End,
    singleLine: Boolean = true,
) {
    Text(
        text,
        Modifier.weight(weight),
        style = style,
        color = color,
        textAlign = align,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        softWrap = !singleLine,
        autoSize = if (singleLine) shrinkToFit(style) else null,
    )
}

/** Values never wrap: with a large font they get a little smaller instead (dates broke as "11/30/2" + "6"). */
private fun shrinkToFit(style: androidx.compose.ui.text.TextStyle) =
    TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)

@Composable
private fun DiaryTable(
    rows: List<DiaryRow>,
    padding: PaddingValues,
    onOpenEntry: (Long) -> Unit,
    header: @Composable () -> Unit,
) {
    // Short dates (30/11/26) leave room for the weight column on a phone.
    val dates = dateFormatter(FormatStyle.SHORT)
    val locale = currentLocale()
    LazyColumn(
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + 88.dp, // keep the last row clear of the + button
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "this-week") { header() }
        item(key = "header") {
            val header = MaterialTheme.typography.labelMedium
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Cell(stringResource(R.string.col_date), DateWeight, header, muted, TextAlign.Start, singleLine = false)
                Cell(stringResource(R.string.col_glucose), 1f, header, muted, singleLine = false)
                Cell(stringResource(R.string.col_pressure), 1.2f, header, muted, singleLine = false)
                Cell(stringResource(R.string.col_pulse), 0.7f, header, muted, singleLine = false)
                Cell(stringResource(R.string.col_weight), 1f, header, muted, singleLine = false)
                Box(Modifier.size(EditColumnWidth))
            }
            HorizontalDivider()
        }
        items(
            rows,
            key = { row ->
                when (row) {
                    is DiaryRow.EntryRow -> "e${row.item.entry.id}"
                    is DiaryRow.MissedRow -> "w${row.week.monday}"
                }
            },
        ) { row ->
            when (row) {
                is DiaryRow.EntryRow -> {
                    val e = row.item.entry
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEntry(e.id) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.weight(DateWeight), verticalAlignment = Alignment.CenterVertically) {
                            val body = MaterialTheme.typography.bodyLarge
                            Text(
                                row.at.format(dates),
                                Modifier.weight(1f, fill = false),
                                style = body,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = shrinkToFit(body),
                            )
                            if (!e.note.isNullOrBlank()) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_note),
                                    contentDescription = stringResource(R.string.diary_has_note),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .size(14.dp),
                                )
                            }
                        }
                        val glucose = row.item.glucose
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            val body = MaterialTheme.typography.bodyLarge
                            Text(
                                glucose?.valueMgDl?.toString() ?: "–",
                                style = body,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = shrinkToFit(body),
                            )
                            if (glucose != null && glucose.context != GlucoseContext.FASTING) {
                                Text(
                                    stringResource(glucose.context.labelRes()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                )
                            }
                        }
                        Cell(
                            if (e.systolic != null && e.diastolic != null) {
                                stringResource(R.string.pressure_value, e.systolic, e.diastolic)
                            } else {
                                "–"
                            },
                            1.2f,
                        )
                        Cell(e.pulse?.toString() ?: "–", 0.7f)
                        Cell(e.weightGrams?.let { Weight.format(it, locale) } ?: "–", 1f)
                        // Tapping anywhere on the row edits too; the pencil makes that visible.
                        Box(
                            Modifier
                                .size(EditColumnWidth)
                                .clickable { onOpenEntry(e.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = stringResource(R.string.diary_edit_entry),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                is DiaryRow.MissedRow -> {
                    val muted = MaterialTheme.colorScheme.outline
                    val label = if (LocalPalette.current == Palette.ROMANUS) {
                        stringResource(R.string.diary_missed_week_roman, RomanNumerals.of(row.week.number))
                    } else {
                        stringResource(R.string.diary_missed_week, row.week.number)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .semantics(mergeDescendants = true) { contentDescription = label },
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val small = MaterialTheme.typography.bodyMedium
                        Cell(row.week.monday.format(dates), DateWeight, small, muted, TextAlign.Start)
                        Cell(label, 3.9f, small, muted, TextAlign.Start, singleLine = false)
                        Box(Modifier.size(EditColumnWidth))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ThisWeekCard(progress: WeekProgress?, required: Set<RequiredMeasure>, onAddEntry: () -> Unit) {
    // Nothing required each week: no weekly goal to show.
    if (progress == null) return
    val needed = required.sorted().map { stringResource(it.nameInSentence()) }.joinToString(", ")
    val done = progress.state == WeekProgress.State.DONE
    val weekNumber = if (LocalPalette.current == Palette.ROMANUS) {
        RomanNumerals.of(progress.week.number)
    } else {
        progress.week.number.toString()
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.week_card_title, weekNumber), style = MaterialTheme.typography.titleMedium)
                Text(
                    when (progress.state) {
                        WeekProgress.State.DONE -> stringResource(R.string.week_card_done)
                        WeekProgress.State.PARTIAL -> stringResource(R.string.week_card_partial, needed)
                        WeekProgress.State.NOT_STARTED -> stringResource(R.string.week_card_not_started)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (done) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            } else {
                TextButton(onClick = onAddEntry, modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.diary_add_entry))
                }
            }
        }
    }
}
