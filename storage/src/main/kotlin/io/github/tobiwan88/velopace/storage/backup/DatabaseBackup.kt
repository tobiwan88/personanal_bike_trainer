package io.github.tobiwan88.velopace.storage.backup

import android.content.Context
import android.database.SQLException
import android.net.Uri
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import io.github.tobiwan88.velopace.domain.InputException
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DatabaseBackup(private val context: Context, private val database: TrainingDatabase) {
    /** [document] is a Uri from ACTION_CREATE_DOCUMENT, in a folder the user chose. */
    suspend fun exportTo(document: Uri): Unit = withContext(Dispatchers.IO) {
        val snapshot = File.createTempFile("backup-snapshot", ".db", context.cacheDir)
        try {
            writeSnapshot(snapshot)
            val output = context.contentResolver.openOutputStream(document, "wt")
                ?: throw InputException(Problem.FILE_UNWRITABLE, "Backup document cannot be written")
            output.use { snapshot.inputStream().use { input -> input.copyTo(it) } }
        } finally {
            snapshot.delete()
        }
    }

    /** [document] is a Uri from ACTION_OPEN_DOCUMENT. The app must restart for the restore to take effect. */
    suspend fun stageRestoreFrom(document: Uri) = withContext(Dispatchers.IO) {
        val backup = context.contentResolver.openInputStream(document)
            ?: throw InputException(Problem.FILE_UNREADABLE, "Backup document cannot be read")
        StagedRestore(context).stage(backup)
    }

    internal suspend fun writeSnapshot(target: File) {
        target.delete()
        val quotedPath = target.path.replace("'", "''")
        try {
            database.useWriterConnection { it.executeSQL("VACUUM INTO '$quotedPath'") }
        } catch (e: SQLException) {
            throw IOException("Backup snapshot cannot be written", e)
        }
    }
}
