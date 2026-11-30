package dev.spike.desalute.ui.entry

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.EntryField
import dev.spike.desalute.data.EntryValidator
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.Weight
import dev.spike.desalute.ui.components.currentLocale
import dev.spike.desalute.ui.components.labelRes
import dev.spike.desalute.ui.components.dateFormatter
import dev.spike.desalute.ui.components.message
import dev.spike.desalute.ui.components.timeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryScreen(viewModel: EntryViewModel, onClose: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(s.finished) { if (s.finished) onClose() }

    // Keyboard order: glucose -> systolic -> diastolic -> pulse -> weight -> note -> Done saves.
    val glucoseFocus = remember { FocusRequester() }
    val systolicFocus = remember { FocusRequester() }
    val diastolicFocus = remember { FocusRequester() }
    val pulseFocus = remember { FocusRequester() }
    val weightFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(s.loading, s.isNew) {
        if (!s.loading && s.isNew) runCatching { glucoseFocus.requestFocus() }
    }
    val hints = s.hints
    val lastGlucose = hints?.glucose?.let { stringResource(R.string.hint_last_glucose, it.valueMgDl, stringResource(it.context.labelRes())) }
    val lastPressure = hints?.bloodPressure

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (s.isNew) R.string.entry_title_new else R.string.entry_title_edit))
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    if (!s.isNew && !s.loading) {
                        IconButton(onClick = { confirmingDelete = true }, enabled = !s.saving) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.entry_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (s.loading) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { pickingDate = true }, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_calendar), null, Modifier.padding(end = 8.dp))
                    Text(s.dateTime.toLocalDate().format(dateFormatter()))
                }
                OutlinedButton(onClick = { pickingTime = true }) {
                    Icon(painterResource(R.drawable.ic_schedule), null, Modifier.padding(end = 8.dp))
                    Text(s.dateTime.toLocalTime().format(timeFormatter()))
                }
            }
            s.errors[EntryField.DATE]?.let {
                Text(it.message(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Text(
                stringResource(R.string.entry_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(
                s.glucose, viewModel::onGlucose, R.string.field_glucose, s.errors[EntryField.GLUCOSE]?.message(),
                focus = glucoseFocus, next = systolicFocus, hint = lastGlucose.takeIf { s.glucose.isEmpty() },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlucoseContext.entries.forEach { c ->
                    FilterChip(
                        selected = c == s.glucoseContext,
                        onClick = { viewModel.onGlucoseContext(c) },
                        label = { Text(stringResource(c.labelRes())) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(
                    s.systolic, viewModel::onSystolic, R.string.field_systolic,
                    s.errors[EntryField.SYSTOLIC]?.message(), Modifier.weight(1f),
                    focus = systolicFocus, next = diastolicFocus,
                    hint = lastPressure?.let { stringResource(R.string.hint_last, it.systolic.toString()) }.takeIf { s.systolic.isEmpty() },
                )
                NumberField(
                    s.diastolic, viewModel::onDiastolic, R.string.field_diastolic,
                    s.errors[EntryField.DIASTOLIC]?.message(), Modifier.weight(1f),
                    focus = diastolicFocus, next = pulseFocus,
                    hint = lastPressure?.let { stringResource(R.string.hint_last, it.diastolic.toString()) }.takeIf { s.diastolic.isEmpty() },
                )
            }
            NumberField(
                s.pulse, viewModel::onPulse, R.string.field_pulse, s.errors[EntryField.PULSE]?.message(),
                focus = pulseFocus, next = weightFocus,
                hint = lastPressure?.let { stringResource(R.string.hint_last, it.pulse.toString()) }.takeIf { s.pulse.isEmpty() },
            )
            val locale = currentLocale()
            NumberField(
                s.weight, viewModel::onWeight, R.string.field_weight, s.errors[EntryField.WEIGHT]?.message(),
                focus = weightFocus, next = noteFocus, decimal = true,
                hint = hints?.weightGrams?.let { stringResource(R.string.hint_last, Weight.format(it, locale)) }.takeIf { s.weight.isEmpty() },
            )

            OutlinedTextField(
                value = s.note,
                onValueChange = viewModel::onNote,
                label = { Text(stringResource(R.string.field_note)) },
                supportingText = {
                    val error = s.errors[EntryField.NOTE]?.message()
                    Text(error ?: stringResource(R.string.note_counter, s.note.length, EntryValidator.NOTE_MAX))
                },
                isError = s.errors[EntryField.NOTE] != null,
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    viewModel.save()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(noteFocus),
            )

            s.errors[EntryField.MEASUREMENTS]?.let {
                Text(it.message(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = viewModel::save, enabled = !s.saving, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.entry_save))
            }
        }
    }

    if (pickingDate) {
        val initialUtcMillis = s.dateTime.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val today = LocalDate.now(s.zone)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialUtcMillis,
            selectableDates = object : SelectableDates {
                // The picker works in UTC midnights.
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)

                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        viewModel.onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state = state) }
    }

    if (pickingTime) {
        val state = rememberTimePickerState(
            initialHour = s.dateTime.hour,
            initialMinute = s.dateTime.minute,
            is24Hour = DateFormat.is24HourFormat(LocalContext.current),
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onTime(LocalTime.of(state.hour, state.minute))
                    pickingTime = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(state = state) },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.entry_delete_confirm_title)) },
            text = { Text(stringResource(R.string.entry_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.entry_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    error: String?,
    modifier: Modifier = Modifier,
    focus: FocusRequester? = null,
    next: FocusRequester? = null,
    hint: String? = null,
    decimal: Boolean = false,
) {
    val supporting = error ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
            autoCorrectEnabled = false,
        ),
        // Explicit order: plain "Next" would stop on the glucose type chips in between.
        keyboardActions = KeyboardActions(onNext = { next?.requestFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .let { if (focus != null) it.focusRequester(focus) else it },
    )
}
