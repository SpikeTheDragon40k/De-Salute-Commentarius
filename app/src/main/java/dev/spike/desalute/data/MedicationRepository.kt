package dev.spike.desalute.data

import kotlinx.coroutines.flow.Flow

class MedicationRepository(
    private val dao: MedicationDao,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<MedicationWithTimes>> = dao.observeAll()

    fun observeLogsSince(fromMillis: Long): Flow<List<DoseLog>> = dao.observeLogsSince(fromMillis)

    suspend fun get(id: Long): MedicationWithTimes? = dao.get(id)

    /** Oldest first. */
    suspend fun getAll(): List<MedicationWithTimes> = dao.getAll()

    suspend fun getAllLogs(): List<DoseLog> = dao.getAllLogs()

    suspend fun count(): Int = dao.countMedications()

    suspend fun add(m: Medication, times: List<MedicationTime>): Long {
        val t = now()
        return dao.insertWithTimes(m.copy(id = 0, createdAt = t, updatedAt = t), times)
    }

    suspend fun update(m: Medication, times: List<MedicationTime>) = dao.updateWithTimes(m.copy(updatedAt = now()), times)

    suspend fun delete(id: Long) = dao.deleteMedication(id)

    suspend fun addBox(m: Medication) = dao.adjustStock(m.id, m.unitsPerBox, now())

    /** @return the new log's id, or null if that slot was already recorded. */
    suspend fun record(log: DoseLog): Long? = dao.record(log, now())

    suspend fun undo(logId: Long) = dao.undo(logId, now())

    suspend fun replaceAll(items: List<MedicationWithTimes>, logs: List<DoseLog>) = dao.replaceAll(items, logs)
}
