package dev.spike.desalute.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.spike.desalute.security.DbKeyProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val name = "test-diary.db"

    private fun key(fill: Int) = DbKeyProvider.toSqlCipherRawKey(ByteArray(32) { fill.toByte() })

    @Before
    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private fun entry(at: Long) = Entry(
        measuredAt = at, zoneId = "Europe/Rome", systolic = 130, diastolic = 85, pulse = 70,
        note = "ok", createdAt = 0, updatedAt = 0,
    )

    @Test
    fun storesAndReadsEntriesNewestFirst() = runBlocking {
        val db = AppDatabase.open(context, key(1), name)
        val repo = EntryRepository(db.entryDao())
        repo.add(entry(1_000), listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 95)))
        repo.add(entry(2_000), listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 101)))
        val all = repo.observeAll().first()
        assertEquals(listOf(2_000L, 1_000L), all.map { it.entry.measuredAt })
        assertEquals(101, all.first().fastingGlucose?.valueMgDl)
        db.close()
    }

    @Test
    fun deletingEntryDeletesItsReadings() = runBlocking {
        val db = AppDatabase.open(context, key(1), name)
        val repo = EntryRepository(db.entryDao())
        val id = repo.add(entry(1_000), listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 95)))
        repo.delete(id)
        assertNull(repo.get(id))
        val orphans = db.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM glucose_readings").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, orphans)
        db.close()
    }

    @Test
    fun wrongKeyCannotOpenDatabase() {
        AppDatabase.open(context, key(1), name).close()
        try {
            AppDatabase.open(context, key(2), name).close()
            fail("Opened the database with the wrong key")
        } catch (_: Exception) {
            // expected: SQLCipher reports "file is not a database"
        }
    }

    @Test
    fun fileOnDiskIsNotPlainSqlite() {
        AppDatabase.open(context, key(1), name).close()
        val header = context.getDatabasePath(name).inputStream().use { it.readNBytes(16) }
        assertFalse(String(header, Charsets.US_ASCII).startsWith("SQLite format 3"))
    }
}
