package dev.spike.desalute.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {
    @Transaction
    @Query("SELECT * FROM medications ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<MedicationWithTimes>>

    @Transaction
    @Query("SELECT * FROM medications ORDER BY id")
    suspend fun getAll(): List<MedicationWithTimes>

    @Transaction
    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun get(id: Long): MedicationWithTimes?

    @Query("SELECT * FROM dose_logs WHERE at >= :fromMillis OR scheduledAt >= :fromMillis ORDER BY at DESC")
    fun observeLogsSince(fromMillis: Long): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs ORDER BY at")
    suspend fun getAllLogs(): List<DoseLog>

    @Query("SELECT * FROM dose_logs WHERE id = :id")
    suspend fun getLog(id: Long): DoseLog?

    @Query("SELECT * FROM dose_logs WHERE medicationId = :medicationId AND scheduledAt = :scheduledAt LIMIT 1")
    suspend fun findLog(medicationId: Long, scheduledAt: Long): DoseLog?

    @Insert
    suspend fun insertMedication(m: Medication): Long

    @Update
    suspend fun updateMedication(m: Medication)

    @Insert
    suspend fun insertTimes(times: List<MedicationTime>)

    @Query("DELETE FROM medication_times WHERE medicationId = :medicationId")
    suspend fun deleteTimesOf(medicationId: Long)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun deleteMedication(id: Long)

    @Insert
    suspend fun insertLog(log: DoseLog): Long

    @Insert
    suspend fun insertLogs(logs: List<DoseLog>)

    @Query("DELETE FROM dose_logs WHERE id = :id")
    suspend fun deleteLog(id: Long)

    /** Adds [delta] units (negative to remove), never going below zero. */
    @Query("UPDATE medications SET stock = MAX(0, stock + :delta), updatedAt = :now WHERE id = :id")
    suspend fun adjustStock(id: Long, delta: Int, now: Long)

    @Query("DELETE FROM medications")
    suspend fun deleteAllMedications()

    @Query("SELECT COUNT(*) FROM medications")
    suspend fun countMedications(): Int

    @Transaction
    suspend fun insertWithTimes(m: Medication, times: List<MedicationTime>): Long {
        val id = insertMedication(m)
        insertTimes(times.map { it.copy(id = 0, medicationId = id) })
        return id
    }

    @Transaction
    suspend fun updateWithTimes(m: Medication, times: List<MedicationTime>) {
        updateMedication(m)
        deleteTimesOf(m.id)
        insertTimes(times.map { it.copy(id = 0, medicationId = m.id) })
    }

    /**
     * Records a dose and takes its units from the stock, in one transaction. A slot already
     * answered is left as it is, so a double tap can't count a dose twice.
     */
    @Transaction
    suspend fun record(log: DoseLog, now: Long): Long? {
        if (log.scheduledAt != null && findLog(log.medicationId, log.scheduledAt) != null) return null
        val id = insertLog(log)
        if (log.status == DoseStatus.TAKEN) adjustStock(log.medicationId, -log.units, now)
        return id
    }

    /** Undoes a record: the log goes and a taken dose's units return to the stock. */
    @Transaction
    suspend fun undo(logId: Long, now: Long) {
        val log = getLog(logId) ?: return
        deleteLog(logId)
        if (log.status == DoseStatus.TAKEN) adjustStock(log.medicationId, log.units, now)
    }

    /** Restore: medications, times and logs become exactly these, with fresh ids. */
    @Transaction
    suspend fun replaceAll(items: List<MedicationWithTimes>, logs: List<DoseLog>) {
        deleteAllMedications() // times and logs go with them (cascade)
        val ids = HashMap<Long, Long>()
        for (item in items) ids[item.medication.id] = insertWithTimes(item.medication.copy(id = 0), item.times)
        insertLogs(logs.mapNotNull { l -> ids[l.medicationId]?.let { l.copy(id = 0, medicationId = it) } })
    }
}
