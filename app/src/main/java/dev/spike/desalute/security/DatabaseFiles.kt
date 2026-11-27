package dev.spike.desalute.security

import java.io.File

/** The on-disk database files, without opening them. */
interface DatabaseFiles {
    fun exists(): Boolean

    fun delete()
}

class SqliteDatabaseFiles(private val dbFile: File) : DatabaseFiles {
    override fun exists(): Boolean = dbFile.exists()

    override fun delete() {
        for (suffix in listOf("", "-journal", "-wal", "-shm")) File(dbFile.path + suffix).delete()
    }
}
