package dev.spike.desalute.ui.medication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.MedicationValidator
import dev.spike.desalute.data.MedicationValidator.Field
import dev.spike.desalute.ui.settings.DayChips
import dev.spike.desalute.ui.settings.TimeButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationEditScreen(viewModel: MedicationEditViewModel, onClose: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    var confirmingDelete by remember { mutableStateOf(false) }
    LaunchedEffect(s.finished) { if (s.finished) onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.isNew) R.string.med_new_title else R.string.med_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    if (!s.isNew && !s.loading) {
                        IconButton(onClick = { confirmingDelete = true }) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.med_delete))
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
            OutlinedTextField(
                value = s.name,
                onValueChange = viewModel::onName,
                label = { Text(stringResource(R.string.med_name)) },
                isError = Field.NAME in s.errors,
                supportingText = if (Field.NAME in s.errors) {
                    { Text(stringResource(R.string.med_name_error)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CountField(
                    s.unitsPerBox, viewModel::onUnitsPerBox, R.string.med_units_per_box,
                    error = if (Field.UNITS_PER_BOX in s.errors) R.string.med_units_per_box_error else null,
                    modifier = Modifier.weight(1f),
                )
                CountField(
                    s.stock, viewModel::onStock, R.string.med_stock_now,
                    error = if (Field.STOCK in s.errors) R.string.med_stock_error else null,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                stringResource(R.string.med_units_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CountField(
                s.reorderDays, viewModel::onReorderDays, R.string.med_reorder_days,
                error = if (Field.REORDER_DAYS in s.errors) R.string.med_reorder_days_error else null,
                hint = R.string.med_reorder_days_hint,
            )

            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(stringResource(R.string.med_times), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (Field.TIMES in s.errors) R.string.med_times_error else R.string.med_times_hint),
                style = MaterialTheme.typography.bodySmall,
                color = if (Field.TIMES in s.errors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            s.times.forEachIndexed { i, row ->
                TimeEditor(
                    row = row,
                    onTime = { viewModel.onTime(i, it) },
                    onToggleDay = { viewModel.toggleDay(i, it) },
                    onUnits = { viewModel.onUnits(i, it) },
                    onRemove = { viewModel.removeTime(i) },
                )
            }
            if (s.times.size < MedicationValidator.MAX_TIMES) {
                OutlinedButton(onClick = viewModel::addTime) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.med_add_time))
                }
            }
            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.entry_save))
            }
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.med_delete_confirm_title)) },
            text = { Text(stringResource(R.string.med_delete_confirm_body)) },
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
private fun TimeEditor(
    row: TimeRow,
    onTime: (java.time.LocalTime) -> Unit,
    onToggleDay: (java.time.DayOfWeek) -> Unit,
    onUnits: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeButton(row.time, onTime)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onUnits(-1) }, enabled = row.units > MedicationValidator.UNITS_PER_DOSE.first) {
                    Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semanticsLabel(R.string.med_units_less))
                }
                Text(pluralStringResource(R.plurals.med_units, row.units, row.units))
                TextButton(onClick = { onUnits(1) }, enabled = row.units < MedicationValidator.UNITS_PER_DOSE.last) {
                    Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semanticsLabel(R.string.med_units_more))
                }
            }
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.med_remove_time))
            }
        }
        DayChips(selected = row.days, onClick = onToggleDay)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Modifier.semanticsLabel(label: Int): Modifier {
    val text = stringResource(label)
    return this.semantics { contentDescription = text }
}

@Composable
private fun CountField(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    error: Int?,
    modifier: Modifier = Modifier,
    hint: Int? = null,
) {
    val supporting = error ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = supporting?.let { { Text(stringResource(it)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next, autoCorrectEnabled = false),
        modifier = modifier.fillMaxWidth(),
    )
}
