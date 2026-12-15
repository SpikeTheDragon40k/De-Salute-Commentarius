package dev.spike.desalute.security

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import dev.spike.desalute.data.EntryRepository
import dev.spike.desalute.data.MedicationRepository

/**
 * Everything that exists only while the diary is unlocked. Screens behind the lock keep their
 * ViewModels in this session's [viewModelStore], so locking clears them along with the database.
 */
interface Session : ViewModelStoreOwner, AutoCloseable {
    val entries: EntryRepository
    val medications: MedicationRepository
}

class DatabaseSession(
    override val entries: EntryRepository,
    override val medications: MedicationRepository,
    private val closeDatabase: () -> Unit,
) : Session {
    override val viewModelStore = ViewModelStore()

    override fun close() {
        viewModelStore.clear()
        closeDatabase()
    }
}
