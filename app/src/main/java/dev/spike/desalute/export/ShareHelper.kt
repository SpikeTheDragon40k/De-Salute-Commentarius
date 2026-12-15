package dev.spike.desalute.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Exports are the only plaintext files the app writes. They live in cache/exports/, are shared
 * with a temporary read grant, and are deleted when the next export starts and at every app start.
 */
object ShareHelper {
    fun exportDir(context: Context) = File(context.cacheDir, "exports")

    fun clear(context: Context) {
        exportDir(context).listFiles()?.forEach { it.delete() }
    }

    fun newFile(context: Context, name: String): File {
        clear(context)
        return File(exportDir(context).apply { mkdirs() }, name)
    }

    /** Several files of one export (the CSV and the dose history), after a single clear. */
    fun newFiles(context: Context, vararg names: String): List<File> {
        clear(context)
        val dir = exportDir(context).apply { mkdirs() }
        return names.map { File(dir, it) }
    }

    fun share(context: Context, files: List<File>, mimeType: String, chooserTitle: String) {
        val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.exports", it) }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
            .setType(mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
}
