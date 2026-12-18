package dev.spike.desalute.ui.medication

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.spike.desalute.reminder.DoseNotifications
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseSlots.isOn
import dev.spike.desalute.data.DoseSlots.localTime
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.ui.components.LocalizedDates
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.dateFormatter
import dev.spike.desalute.ui.components.timeFormatter
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationsScreen(
    viewModel: MedicationsViewModel,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onBack: () -> Unit,
    doseReminders: Boolean = true,
    onOpenStock: () -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val alarms = remember { context.getSystemService(AlarmManager::class.java) }
    var exactAllowed by remember { mutableStateOf(alarms.canScheduleExactAlarms()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // The user is here to record doses: the reminder has done its job.
        DoseNotifications.dismiss(context)
        exactAllowed = alarms.canScheduleExactAlarms()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.meds_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenStock) {
                        Icon(painterResource(R.drawable.ic_shelves), stringResource(R.string.stock_title))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.meds_add))
            }
        },
    ) { padding ->
        val u = ui ?: return@Scaffold
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 88.dp, // clear of the + button
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (doseReminders && !exactAllowed && u.medications.any { it.item.times.isNotEmpty() }) {
                item {
                    Column(Modifier.padding(top = 8.dp)) {
                        Muted(stringResource(R.string.dose_exact_off))
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)),
                            )
                        }) { Text(stringResource(R.string.dose_exact_open)) }
                    }
                }
            }
            if (u.medications.isEmpty()) {
                item { Text(stringResource(R.string.meds_empty), Modifier.padding(vertical = 16.dp)) }
            } else {
                item { SectionTitle(R.string.meds_today) }
                if (u.today.isEmpty()) {
                    item { Muted(stringResource(R.string.meds_today_none)) }
                }
                items(u.today, key = { "t${it.slot.medicationId}-${it.slot.at}" }) { row ->
                    DoseRowView(row, showDate = false, onTake = { viewModel.take(row) }, onSkip = { viewModel.skip(row) }, onUndo = viewModel::undo)
                }
                if (u.unconfirmed.isNotEmpty()) {
                    item {
                        SectionTitle(R.string.meds_unconfirmed)
                        Muted(stringResource(R.string.meds_unconfirmed_hint))
                    }
                    items(u.unconfirmed, key = { "u${it.slot.medicationId}-${it.slot.at}" }) { row ->
                        DoseRowView(
                            row,
                            showDate = true,
                            onTake = { viewModel.takenAtScheduledTime(row) },
                            onSkip = { viewModel.skip(row) },
                            onUndo = viewModel::undo,
                            skipLabel = R.string.dose_not_taken,
                        )
                    }
                }
                item { SectionTitle(R.string.meds_yours) }
                items(u.medications, key = { "m${it.item.medication.id}" }) { row ->
                    MedicationCard(
                        row,
                        onEdit = { onEdit(row.item.medication.id) },
                        onAddBox = { viewModel.addBox(row.item) },
                        onTakeNow = { viewModel.takeNow(row.item) },
                    )
                }
            }
            item { Muted(stringResource(R.string.meds_notice), Modifier.padding(top = 16.dp)) }
        }
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun DoseRowView(
    row: DoseRow,
    showDate: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: (dev.spike.desalute.data.DoseLog) -> Unit,
    skipLabel: Int = R.string.dose_skip,
) {
    val times = timeFormatter()
    val dates = dateFormatter(FormatStyle.SHORT)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val whenText = if (showDate) "${row.time.format(dates)} ${row.time.format(times)}" else row.time.format(times)
                Text("$whenText · ${row.name}", style = MaterialTheme.typography.bodyLarge)
                Muted(pluralStringResource(R.plurals.med_units, row.slot.units, row.slot.units))
            }
            val log = row.log
            if (log == null) {
                TextButton(onClick = onSkip) { Text(stringResource(skipLabel)) }
                FilledTonalButton(onClick = onTake) { Text(stringResource(R.string.dose_take)) }
            } else {
                val done = if (log.status == DoseStatus.TAKEN) {
                    val zone = runCatching { ZoneId.of(log.zoneId) }.getOrDefault(row.time.zone)
                    stringResource(R.string.dose_taken_at, Instant.ofEpochMilli(log.at).atZone(zone).format(times))
                } else {
                    stringResource(R.string.dose_skipped)
                }
                Muted(done)
                TextButton(onClick = { onUndo(log) }) { Text(stringResource(R.string.dose_undo)) }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationCard(row: MedicationRow, onEdit: () -> Unit, onAddBox: () -> Unit, onTakeNow: () -> Unit) {
    val m = row.item.medication
    Card(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium)
            Muted(scheduleSummary(row.item.times))
            val left = stringResource(R.string.med_left, pluralStringResource(R.plurals.med_units, m.stock, m.stock))
            val days = row.daysLeft?.let { pluralStringResource(R.plurals.med_days_left, it, it) }
            Text(if (days != null) "$left · $days" else left, style = MaterialTheme.typography.bodyMedium)
            if (row.needsReorder) {
                // Neutral emphasis: running low is about the box, not about health.
                Text(stringResource(R.string.med_reorder), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                OutlinedButton(onClick = onAddBox) { Text(stringResource(R.string.med_add_box)) }
                OutlinedButton(onClick = onTakeNow) { Text(stringResource(R.string.med_take_now)) }
            }
        }
    }
}

@Composable
private fun scheduleSummary(times: List<MedicationTime>): String {
    if (times.isEmpty()) return stringResource(R.string.med_as_needed)
    val locale = currentLocale()
    val fmt = timeFormatter()
    val everyDay = stringResource(R.string.med_every_day)
    return times.sortedBy { it.minuteOfDay }.joinToString(" · ") { t ->
        val days = if (t.daysMask and DoseSlots.EVERY_DAY == DoseSlots.EVERY_DAY) {
            everyDay
        } else {
            DayOfWeek.entries.filter { t.isOn(it) }.joinToString(", ") { LocalizedDates.dayShort(it, locale) }
        }
        val units = if (t.units > 1) " ×${t.units}" else ""
        "${t.localTime().format(fmt)}$units ($days)"
    }
}
