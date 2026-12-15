package dev.spike.desalute.reminder

import android.util.AtomicFile
import dev.spike.desalute.security.BlobCipher
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The [DosePlan] on disk, encrypted with the settings key, so alarms can be planned and shown
 * while the diary is locked. An unreadable file reads as an empty plan: it is rewritten from the
 * database at the next unlock.
 */
class DosePlanStore(file: File, private val cipher: BlobCipher) {
    private val atomic = AtomicFile(file)
    private val mutex = Mutex()

    suspend fun read(): DosePlan = mutex.withLock { load() }

    suspend fun update(change: (DosePlan) -> DosePlan): DosePlan = mutex.withLock {
        val next = change(load())
        withContext(Dispatchers.IO) {
            val out = atomic.startWrite()
            try {
                out.write(cipher.encrypt(DosePlan.encode(next)))
                atomic.finishWrite(out)
            } catch (e: IOException) {
                atomic.failWrite(out)
                throw e
            }
        }
        next
    }

    suspend fun clear() = mutex.withLock { withContext(Dispatchers.IO) { atomic.delete() } }

    private suspend fun load(): DosePlan = withContext(Dispatchers.IO) {
        try {
            DosePlan.decode(cipher.decrypt(atomic.readFully()))
        } catch (_: IOException) {
            DosePlan()
        } catch (_: GeneralSecurityException) {
            DosePlan()
        }
    }
}
