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

    fun share(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
}
