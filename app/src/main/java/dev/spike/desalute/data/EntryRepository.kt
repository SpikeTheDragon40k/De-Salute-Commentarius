package dev.spike.desalute.data

import kotlinx.coroutines.flow.Flow

class EntryRepository(
    private val dao: EntryDao,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<EntryWithReadings>> = dao.observeAll()

    /** Oldest first. */
    suspend fun getAll(): List<EntryWithReadings> = dao.getAll()

    suspend fun get(id: Long): EntryWithReadings? = dao.get(id)

    suspend fun add(entry: Entry, readings: List<GlucoseReading>): Long {
        val t = now()
        return dao.insertWithReadings(entry.copy(id = 0, createdAt = t, updatedAt = t), readings)
    }

    suspend fun update(entry: Entry, readings: List<GlucoseReading>) {
        dao.updateWithReadings(entry.copy(updatedAt = now()), readings)
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /** Restore: the diary becomes exactly [items], in one transaction. */
    suspend fun replaceAll(items: List<EntryWithReadings>) = dao.replaceAll(items)
}
