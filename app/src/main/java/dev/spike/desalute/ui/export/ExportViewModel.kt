package dev.spike.desalute.ui.export

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.SettingsRepository
import dev.spike.desalute.export.CsvWriter
import dev.spike.desalute.export.DateRange
import dev.spike.desalute.export.PdfReportWriter
import dev.spike.desalute.export.RangePreset
import dev.spike.desalute.export.ReportBuilder
import dev.spike.desalute.export.ShareHelper
import java.io.File
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExportFormat(val mimeType: String) { PDF("application/pdf"), CSV("text/csv") }

data class ExportState(
    val preset: RangePreset = RangePreset.LAST_3_MONTHS,
    val customFrom: LocalDate,
    val customTo: LocalDate,
    val format: ExportFormat = ExportFormat.PDF,
    val busy: Boolean = false,
    val failed: Boolean = false,
    /** A finished file waiting to be handed to the share sheet. */
    val ready: File? = null,
)

class ExportViewModel(
    private val context: Application,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Clock,
) : ViewModel() {
    private val today get() = LocalDate.now(clock())
    private val _state = MutableStateFlow(ExportState(customFrom = today.minusMonths(1), customTo = today))
    val state: StateFlow<ExportState> = _state.asStateFlow()

    fun setPreset(p: RangePreset) = _state.update { it.copy(preset = p) }
    fun setFormat(f: ExportFormat) = _state.update { it.copy(format = f) }
    fun setCustomFrom(d: LocalDate) = _state.update { it.copy(customFrom = d) }
    fun setCustomTo(d: LocalDate) = _state.update { it.copy(customTo = d) }

    fun export() {
        val s = _state.value
        if (s.busy) return
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val day = today
                    val range = DateRange.of(s.preset, day, s.customFrom, s.customTo)
                    val model = ReportBuilder.build(entries.getAll(), range, day, settings.current().requiredMeasures)
                    when (s.format) {
                        ExportFormat.PDF -> ShareHelper.newFile(context, "desalute-report-$day.pdf").also { f ->
                            f.outputStream().use { out ->
                                PdfReportWriter(context).write(model, settings.current().pdfName, day, out)
                            }
                        }
                        ExportFormat.CSV -> ShareHelper.newFile(context, "desalute-export-$day.csv").also { f ->
                            val language = context.resources.configuration.locales[0].toLanguageTag()
                            f.writeText(CsvWriter.write(model.entries, CsvWriter.delimiterFor(language)))
                        }
                    }
                }
            }.getOrNull()
            _state.update { it.copy(busy = false, failed = file == null, ready = file) }
        }
    }

    fun shared() = _state.update { it.copy(ready = null) }

    companion object {
        fun factory(
            context: Application,
            entries: EntryRepository,
            settings: SettingsRepository,
            clock: () -> Clock,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExportViewModel(context, entries, settings, clock) }
        }
    }
}
