package dev.spike.desalute.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Transaction
    @Query("SELECT * FROM entries ORDER BY measuredAt DESC")
    fun observeAll(): Flow<List<EntryWithReadings>>

    @Transaction
    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun get(id: Long): EntryWithReadings?

    @Transaction
    @Query("SELECT * FROM entries ORDER BY measuredAt ASC")
    suspend fun getAll(): List<EntryWithReadings>

    @Query("DELETE FROM entries")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun count(): Int

    @Insert
    suspend fun insertEntry(entry: Entry): Long

    @Update
    suspend fun updateEntry(entry: Entry)

    @Insert
    suspend fun insertReadings(readings: List<GlucoseReading>)

    @Query("DELETE FROM glucose_readings WHERE entryId = :entryId")
    suspend fun deleteReadingsOf(entryId: Long)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Transaction
    suspend fun insertWithReadings(entry: Entry, readings: List<GlucoseReading>): Long {
        val id = insertEntry(entry)
        insertReadings(readings.map { it.copy(id = 0, entryId = id) })
        return id
    }

    @Transaction
    suspend fun replaceAll(items: List<EntryWithReadings>) {
        deleteAll()
        for (item in items) insertWithReadings(item.entry.copy(id = 0), item.readings)
    }

    @Transaction
    suspend fun updateWithReadings(entry: Entry, readings: List<GlucoseReading>) {
        updateEntry(entry)
        deleteReadingsOf(entry.id)
        insertReadings(readings.map { it.copy(id = 0, entryId = entry.id) })
    }
}
