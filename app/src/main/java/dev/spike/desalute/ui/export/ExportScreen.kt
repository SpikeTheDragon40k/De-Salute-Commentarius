package dev.spike.desalute.ui.export

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.export.RangePreset
import dev.spike.desalute.export.ShareHelper
import dev.spike.desalute.ui.components.DateButton
import java.time.LocalDate

@StringRes
private fun RangePreset.labelRes() = when (this) {
    RangePreset.LAST_3_MONTHS -> R.string.export_range_3_months
    RangePreset.LAST_YEAR -> R.string.export_range_year
    RangePreset.ALL -> R.string.export_range_all
    RangePreset.CUSTOM -> R.string.export_range_custom
}

@StringRes
private fun ExportFormat.labelRes() = when (this) {
    ExportFormat.PDF -> R.string.export_format_pdf
    ExportFormat.CSV -> R.string.export_format_csv
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(viewModel: ExportViewModel, onBeforeShare: () -> Unit, onBack: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.export_share_title)

    LaunchedEffect(s.ready) {
        val files = s.ready ?: return@LaunchedEffect
        onBeforeShare()
        ShareHelper.share(context, files, s.format.mimeType, chooserTitle)
        viewModel.shared()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.export_range), style = MaterialTheme.typography.titleMedium)
            Options(RangePreset.entries, s.preset, { it.labelRes() }, viewModel::setPreset)
            if (s.preset == RangePreset.CUSTOM) {
                val today = LocalDate.now()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    DateButton(s.customFrom, today, viewModel::setCustomFrom, Modifier.weight(1f))
                    Text("–")
                    DateButton(s.customTo, today, viewModel::setCustomTo, Modifier.weight(1f))
                }
            }

            Text(
                stringResource(R.string.export_format),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            Options(ExportFormat.entries, s.format, { it.labelRes() }, viewModel::setFormat)
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = s.includeMedications, role = Role.Switch, onValueChange = viewModel::setIncludeMedications)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.export_include_meds), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(
                            if (s.format == ExportFormat.PDF) R.string.export_include_meds_pdf else R.string.export_include_meds_csv,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = s.includeMedications, onCheckedChange = null)
            }
            if (s.format == ExportFormat.PDF) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = s.includeCharts, role = Role.Switch, onValueChange = viewModel::setIncludeCharts)
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.export_include_charts), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.export_include_charts_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = s.includeCharts, onCheckedChange = null)
                }
            }

            Text(
                stringResource(R.string.export_privacy_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
            if (s.failed) {
                Text(stringResource(R.string.export_failed), color = MaterialTheme.colorScheme.error)
            }
            if (s.busy) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            } else {
                Button(onClick = viewModel::export, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(stringResource(R.string.export_action))
                }
            }
        }
    }
}

@Composable
private fun <T> Options(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(option == selected, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(stringResource(label(option)), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
