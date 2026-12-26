package io.github.tobiwan88.biketrainer.storage.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import io.github.tobiwan88.biketrainer.domain.Explained
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.storage.TrainingDatabase
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

class InvalidBackupException(
    override val problem: Problem,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause), Explained

/** Holds a validated backup until the next app start, when no connection to the live database exists. */
internal class StagedRestore(context: Context) {
    private val incoming = context.getDatabasePath("restore-incoming.db")
    private val staged = context.getDatabasePath("restore-staged.db")

    fun stage(backup: InputStream) {
        incoming.parentFile?.mkdirs()
        try {
            incoming.outputStream().use(backup::copyTo)
            validate(incoming)
            keepOffline(incoming)
            move(incoming, staged)
        } finally {
            SQLiteDatabase.deleteDatabase(incoming)
        }
    }

    fun applyTo(database: File) {
        if (!staged.exists()) return
        SQLiteDatabase.deleteDatabase(database)
        move(staged, database)
    }

    private fun validate(file: File) {
        try {
            SQLiteDatabase.openDatabase(file, SQLiteDatabase.OpenParams.Builder().build()).use { database ->
                if (!database.isDatabaseIntegrityOk) throw InvalidBackupException(Problem.BACKUP_DAMAGED, "Backup is damaged")
                if (database.version !in 1..TrainingDatabase.SCHEMA_VERSION) {
                    throw InvalidBackupException(
                        Problem.BACKUP_UNSUPPORTED,
                        "Backup schema ${database.version} is not supported",
                    )
                }
                database.rawQuery("SELECT ftp_watts FROM rider_settings", null).use { it.count }
            }
        } catch (e: SQLiteException) {
            throw InvalidBackupException(Problem.BACKUP_FOREIGN, "File is not a Bike Trainer backup", e)
        }
    }

    /** Restoring must not turn on the network. The rider opts in again in the settings. */
    private fun keepOffline(file: File) {
        SQLiteDatabase.openDatabase(file, SQLiteDatabase.OpenParams.Builder().build()).use {
            if (it.version >= VERSION_WITH_ONLINE_MAP) it.execSQL("UPDATE rider_settings SET online_map = 0")
            if (it.version >= VERSION_WITH_TOPO_MAP) it.execSQL("UPDATE rider_settings SET topo_map = 0")
        }
    }

    private fun move(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private companion object {
        const val VERSION_WITH_ONLINE_MAP = 4
        const val VERSION_WITH_TOPO_MAP = 13
    }
}
