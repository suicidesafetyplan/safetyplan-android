package com.moodtools.safetyplan.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Files handed to other apps: copies in the cache, which only the app someone chose can read. They hold the
 * plan, so they don't stay: after an hour the next start or the next share deletes them. (Not sooner: the
 * other app may still be sending.)
 */
class SharedFiles(private val context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val folder = File(context.cacheDir, "shared")

    suspend fun deleteOld() = withContext(Dispatchers.IO) {
        for (old in folder.listFiles().orEmpty()) if (now() - old.lastModified() > HOUR) old.deleteRecursively()
    }

    /** The share sheet's intent for a copy called [name]. Null when it could not be written. */
    suspend fun share(name: String, mime: String, bytes: ByteArray): Intent? = withContext(Dispatchers.IO) {
        try {
            val file = File(File(folder, now().toString()).apply { mkdirs() }, name)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name.substringBeforeLast('.'))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(name, uri)
            Intent.createChooser(send, null)
        } catch (_: IOException) {
            null
        }
    }

    /** Writes to the place chosen in the save dialog. A file that could not be finished is removed. */
    suspend fun save(to: Uri, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("Nothing to write to")
            stream.use { it.write(bytes) }
            true
        } catch (_: Exception) { // Whatever the other app's provider throws.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) }
            false
        }
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
    }
}
