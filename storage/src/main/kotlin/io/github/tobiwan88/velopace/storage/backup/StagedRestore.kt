package io.github.tobiwan88.velopace.storage.backup

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import android.util.Log
import androidx.room3.RoomDatabase
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.tobiwan88.velopace.domain.Explained
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class InvalidBackupException(
    override val problem: Problem,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause), Explained

/** Holds a validated, migrated backup until the next app start, when no connection to the live database exists. */
internal class StagedRestore(
    private val context: Context,
    private val driver: SQLiteDriver = AndroidSQLiteDriver(),
    private val sync: (FileOutputStream) -> Unit = { it.fd.sync() },
    private val move: (File, File) -> Unit = ::replaceFile,
) {
    private val incoming = context.getDatabasePath("restore-incoming.db")
    private val staged = context.getDatabasePath("restore-staged.db")

    /** Closes [backup] before anything is staged, so that a failure to close it leaves nothing behind. */
    suspend fun stage(backup: InputStream) = oneAtATime.withLock {
        incoming.parentFile?.mkdirs()
        SQLiteDatabase.deleteDatabase(incoming)
        try {
            backup.use { input ->
                FileOutputStream(incoming).use {
                    input.copyTo(it)
                    sync(it)
                }
            }
            checkOrigin(incoming)
            migrateAndKeepOffline()
            move(incoming, staged)
        } catch (e: InvalidBackupException) {
            // A full or failing disk says nothing about the backup.
            if (generateSequence(e.cause) { it.cause }.any { it is SQLiteFullException || it is SQLiteDiskIOException }) {
                throw IOException("Backup cannot be checked", e)
            }
            throw e
        } finally {
            SQLiteDatabase.deleteDatabase(incoming)
        }
    }

    /** The old [database] is only deleted once the staged one has taken its place. */
    fun applyTo(database: File) {
        val previous = database.resolveSibling("previous-${database.name}")
        if (database.exists()) SQLiteDatabase.deleteDatabase(previous)
        if (staged.exists()) {
            try {
                moveDatabase(database, previous, DATABASE_FILES)
                move(staged, database)
                SQLiteDatabase.deleteDatabase(previous)
                return
            } catch (e: IOException) {
                Log.e("StagedRestore", "Restore given up, the old data stays", e)
                staged.delete()
            }
        }
        // The main file last: as long as it is missing, the next start tries again.
        if (!database.exists()) moveDatabase(previous, database, DATABASE_FILES.asReversed())
    }

    private fun checkOrigin(file: File) {
        try {
            SQLiteDatabase.openDatabase(file, SQLiteDatabase.OpenParams.Builder().build()).use { database ->
                if (!database.isDatabaseIntegrityOk) throw damaged()
                if (database.version !in 1..TrainingDatabase.SCHEMA_VERSION) {
                    throw InvalidBackupException(
                        Problem.BACKUP_UNSUPPORTED,
                        "Backup schema ${database.version} is not supported",
                    )
                }
                database.rawQuery("SELECT ftp_watts FROM rider_settings", null).use { it.count }
            }
        } catch (e: SQLiteException) {
            throw InvalidBackupException(Problem.BACKUP_FOREIGN, "File is not a VeloPace backup", e)
        }
    }

    /**
     * Opening the copy like the live database runs the migrations and checks their result.
     * Restoring must not turn on the network. The rider opts in again in the settings.
     */
    private suspend fun migrateAndKeepOffline() {
        val copy = TrainingDatabase.builder(context, incoming.name, driver)
            // Leaves everything in the one file that is moved.
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        try {
            copy.useWriterConnection { it.executeSQL("UPDATE rider_settings SET online_map = 0, topo_map = 0") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw damaged(e)
        } catch (e: SQLException) {
            throw damaged(e)
        } finally {
            copy.close()
        }
    }

    private fun damaged(cause: Throwable? = null) =
        InvalidBackupException(Problem.BACKUP_DAMAGED, "Backup is damaged", cause)

    private fun moveDatabase(from: File, to: File, suffixes: List<String>) = suffixes.forEach {
        val source = File(from.path + it)
        if (source.exists()) move(source, File(to.path + it))
    }

    private companion object {
        val DATABASE_FILES = listOf("", "-journal", "-wal", "-shm")
        val oneAtATime = Mutex()
    }
}

private fun replaceFile(from: File, to: File) {
    Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
}
