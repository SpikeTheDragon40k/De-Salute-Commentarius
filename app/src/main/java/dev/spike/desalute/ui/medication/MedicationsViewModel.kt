package dev.spike.desalute.ui.medication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.spike.desalute.data.DoseLog
import dev.spike.desalute.data.DoseSlot
import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseStatus
import dev.spike.desalute.data.MedicationRepository
import dev.spike.desalute.data.MedicationWithTimes
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One scheduled dose as shown: which medication, when, and what was recorded. */
data class DoseRow(
    val slot: DoseSlot,
    val name: String,
    val time: ZonedDateTime,
    val log: DoseLog?,
)

data class MedicationRow(
    val item: MedicationWithTimes,
    val daysLeft: Int?,
    val needsReorder: Boolean,
)

data class MedicationsUi(
    val today: List<DoseRow>,
    /** Earlier doses (up to [MedicationsViewModel.LOOK_BACK_DAYS] days) with nothing recorded. */
    val unconfirmed: List<DoseRow>,
    val medications: List<MedicationRow>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MedicationsViewModel(
    private val repository: MedicationRepository,
    private val clock: () -> Clock,
) : ViewModel() {
    /** Today's date, checked every minute so the screen moves on at midnight. */
    private val today = flow {
        while (true) {
            emit(LocalDate.now(clock()))
            delay(60_000)
        }
    }

    val ui: StateFlow<MedicationsUi?> = today.flatMapLatest { day ->
        val zone = clock().zone
        val from = day.minusDays(LOOK_BACK_DAYS)
        val fromMillis = from.atStartOfDay(zone).toInstant().toEpochMilli()
        combine(repository.observeAll(), repository.observeLogsSince(fromMillis)) { meds, logs ->
            build(meds, logs, from, day, zone)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun build(meds: List<MedicationWithTimes>, logs: List<DoseLog>, from: LocalDate, day: LocalDate, zone: java.time.ZoneId): MedicationsUi {
        val names = meds.associate { it.medication.id to it.medication.name }
        val states = DoseSlots.withLogs(DoseSlots.between(meds, from, day, zone), logs)
        val rows = states.map { s ->
            DoseRow(s.slot, names[s.slot.medicationId].orEmpty(), Instant.ofEpochMilli(s.slot.at).atZone(zone), s.log)
        }
        val startOfToday = day.atStartOfDay(zone).toInstant().toEpochMilli()
        return MedicationsUi(
            today = rows.filter { it.slot.at >= startOfToday },
            unconfirmed = rows.filter { it.slot.at < startOfToday && it.log == null }.reversed(),
            medications = meds.map { MedicationRow(it, DoseSlots.daysLeft(it), DoseSlots.needsReorder(it)) },
        )
    }

    private fun log(medicationId: Long, scheduledAt: Long?, at: Long, status: DoseStatus, units: Int) = DoseLog(
        medicationId = medicationId,
        scheduledAt = scheduledAt,
        at = at,
        zoneId = clock().zone.id,
        status = status,
        units = if (status == DoseStatus.TAKEN) units else 0,
    )

    /** A dose due today, taken now. */
    fun take(row: DoseRow) = launch { repository.record(log(row.slot.medicationId, row.slot.at, clock().millis(), DoseStatus.TAKEN, row.slot.units)) }

    fun skip(row: DoseRow) = launch { repository.record(log(row.slot.medicationId, row.slot.at, clock().millis(), DoseStatus.SKIPPED, 0)) }

    /** An earlier dose recorded afterwards: taken at its scheduled time. */
    fun takenAtScheduledTime(row: DoseRow) =
        launch { repository.record(log(row.slot.medicationId, row.slot.at, row.slot.at, DoseStatus.TAKEN, row.slot.units)) }

    fun undo(log: DoseLog) = launch { repository.undo(log.id) }

    /** A dose outside the schedule ("as needed"): one unit, now. */
    fun takeNow(item: MedicationWithTimes) =
        launch { repository.record(log(item.medication.id, null, clock().millis(), DoseStatus.TAKEN, 1)) }

    fun addBox(item: MedicationWithTimes) = launch { repository.addBox(item.medication) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        const val LOOK_BACK_DAYS = 7L

        fun factory(repository: MedicationRepository, clock: () -> Clock): ViewModelProvider.Factory = viewModelFactory {
            initializer { MedicationsViewModel(repository, clock) }
        }
    }
}
