package dev.spike.desalute.ui.export

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.export.DoseReport
import dev.spike.desalute.export.DoseReportModel
import java.time.ZonedDateTime
import dev.spike.desalute.data.SettingsRepository
import dev.spike.desalute.export.Charts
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
    /** Medications page in the PDF, or a second file with the dose history next to the CSV. */
    val includeMedications: Boolean = true,
    /** A page of charts in the PDF. */
    val includeCharts: Boolean = true,
    val busy: Boolean = false,
    val failed: Boolean = false,
    /** Finished files waiting to be handed to the share sheet. */
    val ready: List<File>? = null,
)

class ExportViewModel(
    private val context: Application,
    private val entries: EntryRepository,
    private val medications: MedicationRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Clock,
) : ViewModel() {
    private val today get() = LocalDate.now(clock())
    private val _state = MutableStateFlow(ExportState(customFrom = today.minusMonths(1), customTo = today))
    val state: StateFlow<ExportState> = _state.asStateFlow()

    fun setPreset(p: RangePreset) = _state.update { it.copy(preset = p) }
    fun setFormat(f: ExportFormat) = _state.update { it.copy(format = f) }
    fun setIncludeMedications(include: Boolean) = _state.update { it.copy(includeMedications = include) }
    fun setIncludeCharts(include: Boolean) = _state.update { it.copy(includeCharts = include) }
    fun setCustomFrom(d: LocalDate) = _state.update { it.copy(customFrom = d) }
    fun setCustomTo(d: LocalDate) = _state.update { it.copy(customTo = d) }

    fun export() {
        val s = _state.value
        if (s.busy) return
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val files = runCatching {
                withContext(Dispatchers.IO) {
                    val day = today
                    val range = DateRange.of(s.preset, day, s.customFrom, s.customTo)
                    val model = ReportBuilder.build(entries.getAll(), range, day, settings.current().requiredMeasures)
                    val doses = if (s.includeMedications) {
                        DoseReport.build(medications.getAll(), medications.getAllLogs(), range, ZonedDateTime.now(clock()))
                    } else {
                        DoseReportModel(emptyList(), emptyList())
                    }
                    when (s.format) {
                        ExportFormat.PDF -> ShareHelper.newFiles(context, "desalute-report-$day.pdf").onEach { f ->
                            f.outputStream().use { out ->
                                val charts = if (s.includeCharts) Charts.build(model.entries) else emptyList()
                                PdfReportWriter(context).write(model, settings.current().pdfName, day, out, doses.summaries, charts)
                            }
                        }
                        ExportFormat.CSV -> {
                            val language = context.resources.configuration.locales[0].toLanguageTag()
                            val delimiter = CsvWriter.delimiterFor(language)
                            val withDoses = doses.rows.isNotEmpty()
                            val names = listOfNotNull("desalute-export-$day.csv", "desalute-doses-$day.csv".takeIf { withDoses })
                            ShareHelper.newFiles(context, *names.toTypedArray()).also { f ->
                                f[0].writeText(CsvWriter.write(model.entries, delimiter))
                                if (withDoses) f[1].writeText(CsvWriter.writeDoses(doses.rows, delimiter))
                            }
                        }
                    }
                }
            }.getOrNull()
            _state.update { it.copy(busy = false, failed = files == null, ready = files) }
        }
    }

    fun shared() = _state.update { it.copy(ready = null) }

    companion object {
        fun factory(
            context: Application,
            entries: EntryRepository,
            medications: MedicationRepository,
            settings: SettingsRepository,
            clock: () -> Clock,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExportViewModel(context, entries, medications, settings, clock) }
        }
    }
}
