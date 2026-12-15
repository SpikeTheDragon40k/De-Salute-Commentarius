package dev.spike.desalute.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: blood pressure and pulse become optional, so an entry can hold glucose only.
 *
 * SQLite cannot drop NOT NULL in place, so `entries` is rebuilt. The glucose readings are copied
 * aside and their table dropped first, so dropping the old `entries` can never cascade-delete
 * them, whether or not foreign keys are being enforced at this moment.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `glucose_readings_v1_copy` (`id` INTEGER NOT NULL, `entryId` INTEGER NOT NULL, `context` TEXT NOT NULL, `valueMgDl` INTEGER NOT NULL, `measuredAt` INTEGER)",
        )
        db.execSQL(
            "INSERT INTO `glucose_readings_v1_copy` SELECT `id`, `entryId`, `context`, `valueMgDl`, `measuredAt` FROM `glucose_readings`",
        )
        db.execSQL(
            "DROP TABLE `glucose_readings`",
        )
        db.execSQL(
            "CREATE TABLE `entries_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `measuredAt` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `systolic` INTEGER, `diastolic` INTEGER, `pulse` INTEGER, `note` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO `entries_new` SELECT `id`, `measuredAt`, `zoneId`, `systolic`, `diastolic`, `pulse`, `note`, `createdAt`, `updatedAt` FROM `entries`",
        )
        db.execSQL(
            "DROP TABLE `entries`",
        )
        db.execSQL(
            "ALTER TABLE `entries_new` RENAME TO `entries`",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_entries_measuredAt` ON `entries` (`measuredAt`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `glucose_readings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryId` INTEGER NOT NULL, `context` TEXT NOT NULL, `valueMgDl` INTEGER NOT NULL, `measuredAt` INTEGER DEFAULT NULL, FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `glucose_readings` SELECT `id`, `entryId`, `context`, `valueMgDl`, `measuredAt` FROM `glucose_readings_v1_copy`",
        )
        db.execSQL(
            "DROP TABLE `glucose_readings_v1_copy`",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_glucose_readings_entryId` ON `glucose_readings` (`entryId`)",
        )
    }
}

/** v2 -> v3: optional body weight. Adding a nullable column needs no rebuild. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `weightGrams` INTEGER DEFAULT NULL")
    }
}

/**
 * v3 -> v4: medications, their scheduled times and the log of doses taken or skipped. Only new
 * tables, so the diary itself is untouched.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `medications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unitsPerBox` INTEGER NOT NULL, `stock` INTEGER NOT NULL, `reorderDays` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `medication_times` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `medicationId` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `daysMask` INTEGER NOT NULL, `units` INTEGER NOT NULL, FOREIGN KEY(`medicationId`) REFERENCES `medications`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_medication_times_medicationId` ON `medication_times` (`medicationId`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `dose_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `medicationId` INTEGER NOT NULL, `scheduledAt` INTEGER, `at` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `status` TEXT NOT NULL, `units` INTEGER NOT NULL, FOREIGN KEY(`medicationId`) REFERENCES `medications`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_dose_logs_medicationId` ON `dose_logs` (`medicationId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_dose_logs_at` ON `dose_logs` (`at`)")
    }
}

/**
 * Every schema change needs a hand-written migration here and a migration test.
 * Destructive fallback is never enabled.
 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
