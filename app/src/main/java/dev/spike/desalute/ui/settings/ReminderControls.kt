package dev.spike.desalute.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.spike.desalute.R
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.ReminderFrequency
import dev.spike.desalute.data.RequiredMeasure
import dev.spike.desalute.reminder.ReminderPlan
import dev.spike.desalute.ui.components.LocalizedDates
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.timeFormatter
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.temporal.WeekFields

/** Day chips (in the locale's week order) and a time button: one weekly day. */
@Composable
fun ReminderControls(
    day: DayOfWeek,
    time: LocalTime,
    onDay: (DayOfWeek) -> Unit,
    onTime: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    DayChips(selected = setOf(day), onClick = onDay, modifier = modifier, enabled = enabled)
    TimeButton(time, onTime, Modifier.padding(top = 8.dp), enabled)
}

/** Weekly, chosen days or every day; one time for all days or one per day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderFrequencyControls(
    s: AppSettings,
    onFrequency: (ReminderFrequency) -> Unit,
    onWeeklyDay: (DayOfWeek) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onTime: (LocalTime) -> Unit,
    onSameTime: (Boolean) -> Unit,
    onDayTime: (DayOfWeek, LocalTime) -> Unit,
    enabled: Boolean,
) {
    val options = listOf(
        ReminderFrequency.WEEKLY to R.string.reminder_frequency_weekly,
        ReminderFrequency.CHOSEN_DAYS to R.string.reminder_frequency_chosen_days,
        ReminderFrequency.DAILY to R.string.reminder_frequency_daily,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        options.forEachIndexed { i, (frequency, label) ->
            SegmentedButton(
                selected = s.reminderFrequency == frequency,
                onClick = { onFrequency(frequency) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                enabled = enabled,
                label = { Text(stringResource(label), maxLines = 1) },
            )
        }
    }
    when (s.reminderFrequency) {
        ReminderFrequency.WEEKLY -> {
            ReminderControls(s.reminderDay, s.reminderTime, onWeeklyDay, onTime, enabled = enabled)
            return
        }
        ReminderFrequency.CHOSEN_DAYS ->
            DayChips(selected = s.reminderDays, onClick = onToggleDay, enabled = enabled)
        ReminderFrequency.DAILY -> Unit
    }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = s.sameTimeEveryDay, role = Role.Switch, enabled = enabled, onValueChange = onSameTime)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.reminder_same_time),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = s.sameTimeEveryDay, onCheckedChange = null, enabled = enabled)
    }
    if (s.sameTimeEveryDay) {
        TimeButton(s.reminderTime, onTime, enabled = enabled)
    } else {
        val locale = currentLocale()
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        val slots = ReminderPlan.slots(s).toMap()
        weekOrder(firstDay).filter { it in slots }.forEach { day ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    LocalizedDates.dayShort(day, locale),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                TimeButton(slots.getValue(day), { onDayTime(day, it) }, enabled = enabled)
            }
        }
    }
}

private fun weekOrder(firstDay: DayOfWeek) = (0L until 7L).map { firstDay.plus(it) }

/** What a week needs to be complete: one chip per measurement, any number selected. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequiredMeasureChips(selected: Set<RequiredMeasure>, onToggle: (RequiredMeasure) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(R.string.required_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.required_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RequiredMeasure.entries.forEach { m ->
                FilterChip(
                    selected = m in selected,
                    onClick = { onToggle(m) },
                    label = { Text(stringResource(m.chipLabel())) },
                )
            }
        }
    }
}

fun RequiredMeasure.chipLabel(): Int = when (this) {
    RequiredMeasure.FASTING_GLUCOSE -> R.string.required_chip_fasting_glucose
    RequiredMeasure.BLOOD_PRESSURE -> R.string.required_chip_blood_pressure
    RequiredMeasure.WEIGHT -> R.string.required_chip_weight
}

/** Lower-case name for use inside a sentence ("enter fasting glucose, weight"). */
fun RequiredMeasure.nameInSentence(): Int = when (this) {
    RequiredMeasure.FASTING_GLUCOSE -> R.string.measure_fasting_glucose
    RequiredMeasure.BLOOD_PRESSURE -> R.string.measure_blood_pressure
    RequiredMeasure.WEIGHT -> R.string.measure_weight
}

/** One chip per weekday, in the locale's week order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayChips(
    selected: Set<DayOfWeek>,
    onClick: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val locale = currentLocale()
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        weekOrder(WeekFields.of(locale).firstDayOfWeek).forEach { d ->
            FilterChip(
                selected = d in selected,
                onClick = { onClick(d) },
                enabled = enabled,
                label = { Text(LocalizedDates.dayShort(d, locale)) },
            )
        }
    }
}

/** A button showing the time; tapping it opens a time picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(time: LocalTime, onTime: (LocalTime) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var pickingTime by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { pickingTime = true }, enabled = enabled, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_schedule), null, Modifier.padding(end = 8.dp))
        Text(time.format(timeFormatter()))
    }
    if (pickingTime) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = DateFormat.is24HourFormat(LocalContext.current),
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = {
                    onTime(LocalTime.of(state.hour, state.minute))
                    pickingTime = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(state = state) },
        )
    }
}
