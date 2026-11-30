package dev.spike.desalute.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.spike.desalute.R
import dev.spike.desalute.ui.components.LocalizedDates
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.timeFormatter
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.temporal.WeekFields

/** Day chips (in the locale's week order) and a time button. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReminderControls(
    day: DayOfWeek,
    time: LocalTime,
    onDay: (DayOfWeek) -> Unit,
    onTime: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val locale = currentLocale()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    var pickingTime by remember { mutableStateOf(false) }

    FlowRow(modifier = modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        (0L until 7L).map { firstDay.plus(it) }.forEach { d ->
            FilterChip(
                selected = d == day,
                onClick = { onDay(d) },
                enabled = enabled,
                label = { Text(LocalizedDates.dayShort(d, locale)) },
            )
        }
    }
    OutlinedButton(onClick = { pickingTime = true }, enabled = enabled, modifier = Modifier.padding(top = 8.dp)) {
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
