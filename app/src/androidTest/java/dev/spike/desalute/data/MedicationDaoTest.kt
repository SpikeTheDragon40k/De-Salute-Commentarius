package dev.spike.desalute.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.spike.desalute.security.DbKeyProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MedicationDaoTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val name = "test-meds.db"

    private fun key() = DbKeyProvider.toSqlCipherRawKey(ByteArray(32) { 3 })

    @Before
    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private fun med(stock: Int = 20) = Medication(name = "A", unitsPerBox = 20, stock = stock, reorderDays = 7, createdAt = 0, updatedAt = 0)
    private val daily = listOf(MedicationTime(minuteOfDay = 480, daysMask = DoseSlots.EVERY_DAY, units = 2))
    private fun log(id: Long, slot: Long?, status: DoseStatus = DoseStatus.TAKEN, units: Int = 2) =
        DoseLog(medicationId = id, scheduledAt = slot, at = 5_000, zoneId = "UTC", status = status, units = units)

    @Test
    fun takenDoseUsesStockAndUndoGivesItBack() = runBlocking {
        val db = AppDatabase.open(context, key(), name)
        val repo = MedicationRepository(db.medicationDao(), now = { 1L })
        val id = repo.add(med(), daily)
        val logId = repo.record(log(id, 1_000))!!
        assertEquals(18, repo.get(id)!!.medication.stock)
        repo.undo(logId)
        assertEquals(20, repo.get(id)!!.medication.stock)
        assertEquals(0, repo.getAllLogs().size)
        db.close()
    }

    @Test
    fun aSlotCanOnlyBeRecordedOnce() = runBlocking {
        val db = AppDatabase.open(context, key(), name)
        val repo = MedicationRepository(db.medicationDao())
        val id = repo.add(med(), daily)
        repo.record(log(id, 1_000))
        assertNull(repo.record(log(id, 1_000)))
        assertEquals(18, repo.get(id)!!.medication.stock)
        db.close()
    }

    @Test
    fun skippedDoseKeepsStockAndStockNeverGoesNegative() = runBlocking {
        val db = AppDatabase.open(context, key(), name)
        val repo = MedicationRepository(db.medicationDao())
        val id = repo.add(med(stock = 1), daily)
        repo.record(log(id, 1_000, DoseStatus.SKIPPED, units = 0))
        assertEquals(1, repo.get(id)!!.medication.stock)
        repo.record(log(id, null)) // as needed, 2 units
        assertEquals(0, repo.get(id)!!.medication.stock)
        repo.addBox(repo.get(id)!!.medication)
        assertEquals(20, repo.get(id)!!.medication.stock)
        db.close()
    }

    @Test
    fun replaceAllMapsLogsToTheNewIds() = runBlocking {
        val db = AppDatabase.open(context, key(), name)
        val repo = MedicationRepository(db.medicationDao())
        repo.add(med(), daily)
        val items = listOf(MedicationWithTimes(med().copy(id = 77, name = "B"), daily))
        repo.replaceAll(items, listOf(log(77, 1_000), log(99, 2_000)))
        val all = repo.getAll()
        assertEquals(listOf("B"), all.map { it.medication.name })
        assertEquals(1, all.single().times.size)
        // The log of an unknown medication is dropped; the other follows its medication.
        assertEquals(listOf(all.single().medication.id), repo.getAllLogs().map { it.medicationId })
        db.close()
    }
}
