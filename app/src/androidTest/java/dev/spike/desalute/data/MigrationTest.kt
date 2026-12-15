package dev.spike.desalute.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.spike.desalute.security.DbKeyProvider
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val name = "migration-test.db"

    private fun key() = DbKeyProvider.toSqlCipherRawKey(ByteArray(32) { 7 })

    init {
        System.loadLibrary("sqlcipher")
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        SupportOpenHelperFactory(key(), null, false),
    )

    @Before
    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private fun createV1() {
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO entries VALUES (1, 1000, 'Europe/Rome', 130, 85, 70, 'note', 1, 2)")
            execSQL("INSERT INTO entries VALUES (5, 2000, 'Europe/Rome', 120, 80, 60, NULL, 3, 4)")
            execSQL("INSERT INTO glucose_readings VALUES (1, 1, 'FASTING', 95, NULL)")
            execSQL("INSERT INTO glucose_readings VALUES (9, 5, 'FASTING', 101, NULL)")
            close()
        }
    }

    @Test
    fun migrate1To2KeepsEveryRowAndMatchesSchema() {
        createV1()
        // Validates the migrated tables against app/schemas/.../2.json.
        val db = helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)
        db.query("SELECT id, systolic, diastolic, pulse, note FROM entries ORDER BY id").use { c ->
            c.moveToNext(); assertEquals(1L, c.getLong(0)); assertEquals(130, c.getInt(1)); assertEquals("note", c.getString(4))
            c.moveToNext(); assertEquals(5L, c.getLong(0)); assertEquals(60, c.getInt(3)); assertEquals(true, c.isNull(4))
            assertEquals(false, c.moveToNext())
        }
        db.query("SELECT id, entryId, valueMgDl FROM glucose_readings ORDER BY id").use { c ->
            c.moveToNext(); assertEquals(1L, c.getLong(0)); assertEquals(1L, c.getLong(1)); assertEquals(95, c.getInt(2))
            c.moveToNext(); assertEquals(9L, c.getLong(0)); assertEquals(5L, c.getLong(1)); assertEquals(101, c.getInt(2))
            assertEquals(false, c.moveToNext())
        }
        // Blood pressure is optional now.
        db.execSQL("INSERT INTO entries (measuredAt, zoneId, createdAt, updatedAt) VALUES (3000, 'UTC', 5, 5)")
        db.close()
    }

    @Test
    fun migrate2To3AddsEmptyWeightAndKeepsRows() {
        createV1()
        helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2).close()
        val db = helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3)
        db.query("SELECT id, systolic, weightGrams FROM entries ORDER BY id").use { c ->
            c.moveToNext(); assertEquals(1L, c.getLong(0)); assertEquals(130, c.getInt(1)); assertEquals(true, c.isNull(2))
            c.moveToNext(); assertEquals(5L, c.getLong(0)); assertEquals(true, c.isNull(2))
        }
        db.execSQL("UPDATE entries SET weightGrams = 72400 WHERE id = 1")
        db.close()
    }

    @Test
    fun migrate1To3InOneGo() {
        createV1()
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()
    }

    @Test
    fun migrate3To4AddsEmptyMedicationTablesAndKeepsTheDiary() {
        createV1()
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()
        // Validates the new tables against app/schemas/.../4.json.
        val db = helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4)
        db.query("SELECT COUNT(*) FROM entries").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM glucose_readings").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM medications").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.execSQL("INSERT INTO medications VALUES (1, 'A', 20, 20, 7, 0, 0)")
        db.execSQL("INSERT INTO medication_times VALUES (1, 1, 480, 127, 1)")
        db.execSQL("INSERT INTO dose_logs VALUES (1, 1, 1000, 1000, 'UTC', 'TAKEN', 1)")
        db.close()
    }

    @Test
    fun migrate1To4InOneGo() {
        createV1()
        helper.runMigrationsAndValidate(name, 4, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).close()
    }

    @Test
    fun deletingAMedicationAfterMigrationRemovesItsTimesAndLogs() = runBlocking {
        createV1()
        val db = AppDatabase.open(context, key(), name)
        val meds = MedicationRepository(db.medicationDao(), now = { 0L })
        val id = meds.add(
            Medication(name = "A", unitsPerBox = 20, stock = 20, reorderDays = 7, createdAt = 0, updatedAt = 0),
            listOf(MedicationTime(minuteOfDay = 480, daysMask = DoseSlots.EVERY_DAY, units = 1)),
        )
        meds.record(DoseLog(medicationId = id, scheduledAt = 1000, at = 1000, zoneId = "UTC", status = DoseStatus.TAKEN, units = 1))
        assertEquals(19, meds.get(id)!!.medication.stock)
        meds.delete(id)
        val sql = db.openHelper.readableDatabase
        sql.query("SELECT COUNT(*) FROM medication_times").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        sql.query("SELECT COUNT(*) FROM dose_logs").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        assertEquals(2, EntryRepository(db.entryDao()).getAll().size)
        db.close()
    }

    @Test
    fun appOpensMigratedDatabaseAndCascadeStillWorks() = runBlocking {
        createV1()
        val db = AppDatabase.open(context, key(), name)
        val repo = EntryRepository(db.entryDao())
        assertEquals(listOf(1000L, 2000L), repo.getAll().map { it.entry.measuredAt })
        val glucoseOnly = repo.add(
            Entry(measuredAt = 4000, zoneId = "UTC", systolic = null, diastolic = null, pulse = null, note = null, createdAt = 0, updatedAt = 0),
            listOf(GlucoseReading(context = GlucoseContext.POST_MEAL, valueMgDl = 150)),
        )
        assertNull(repo.get(glucoseOnly)!!.entry.systolic)
        repo.delete(1)
        val left = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM glucose_readings").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(2, left)
        db.close()
    }
}
