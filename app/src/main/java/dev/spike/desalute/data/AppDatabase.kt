package dev.spike.desalute.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [Entry::class, GlucoseReading::class, Medication::class, MedicationTime::class, DoseLog::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao

    abstract fun medicationDao(): MedicationDao

    companion object {
        const val NAME = "diary.db"

        /**
         * Opens (creating if needed) the encrypted database with a SQLCipher raw key
         * (`x'<64 hex>'`). The database is opened before returning, so the caller can wipe
         * [rawKey] straight afterwards. WAL is off so SQLCipher never needs the key again
         * to open a second connection.
         */
        fun open(context: Context, rawKey: ByteArray, name: String? = NAME): AppDatabase {
            System.loadLibrary("sqlcipher")
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            } else {
                Room.databaseBuilder(context, AppDatabase::class.java, name)
            }
            val db = builder
                .openHelperFactory(SupportOpenHelperFactory(rawKey, null, false))
                .setJournalMode(JournalMode.TRUNCATE)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL("PRAGMA foreign_keys = ON")
                    }
                })
                .build()
            try {
                db.openHelper.writableDatabase
            } catch (e: Exception) {
                db.close()
                throw e
            }
            return db
        }
    }
}
