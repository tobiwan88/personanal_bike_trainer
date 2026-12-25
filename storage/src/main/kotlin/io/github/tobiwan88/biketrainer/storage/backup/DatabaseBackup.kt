package io.github.tobiwan88.biketrainer.storage.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import io.github.tobiwan88.biketrainer.storage.TrainingDatabase
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DatabaseBackup(private val context: Context, private val database: TrainingDatabase) {
    /** [folder] is a tree Uri from ACTION_OPEN_DOCUMENT_TREE. */
    suspend fun exportTo(folder: Uri): Uri = withContext(Dispatchers.IO) {
        val snapshot = File(context.cacheDir, "backup-snapshot.db")
        try {
            writeSnapshot(snapshot)
            val document = createDocument(folder)
            val output = context.contentResolver.openOutputStream(document)
                ?: throw IOException("Backup document cannot be written")
            output.use { snapshot.inputStream().use { input -> input.copyTo(it) } }
            document
        } finally {
            snapshot.delete()
        }
    }

    /** [document] is a Uri from ACTION_OPEN_DOCUMENT. The app must restart for the restore to take effect. */
    suspend fun stageRestoreFrom(document: Uri) = withContext(Dispatchers.IO) {
        val backup = context.contentResolver.openInputStream(document)
            ?: throw IOException("Backup document cannot be read")
        backup.use(StagedRestore(context)::stage)
    }

    internal suspend fun writeSnapshot(target: File) {
        target.delete()
        val quotedPath = target.path.replace("'", "''")
        database.useWriterConnection { it.executeSQL("VACUUM INTO '$quotedPath'") }
    }

    private fun createDocument(folder: Uri): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss"))
        return DocumentsContract.createDocument(context.contentResolver, parent, MIME_TYPE, "bike-trainer-$timestamp.db")
            ?: throw IOException("Backup document cannot be created")
    }

    private companion object {
        const val MIME_TYPE = "application/octet-stream"
    }
}
