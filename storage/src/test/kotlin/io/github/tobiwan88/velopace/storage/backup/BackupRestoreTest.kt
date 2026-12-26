package io.github.tobiwan88.velopace.storage.backup

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.record
import io.github.tobiwan88.velopace.storage.session.recordedEvents
import io.github.tobiwan88.velopace.storage.settings.RiderSettingsEntity
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRestoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var database = TrainingDatabase.open(context)
    private val live = context.getDatabasePath("training.db")

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a staged backup replaces the data on the next open`() = runBlocking {
        val backup = backupWithFtp(250)
        saveFtp(300)

        stage(backup)
        assertEquals(300, ftp())
        reopen()

        assertEquals(250, ftp())
    }

    @Test
    fun `rides come back with their events and app version`() = runBlocking {
        saveFtp(250)
        val sessionId = database.sessions().insert(
            SessionEntity(title = "Ride", startedAtMs = 0, ftpWatts = 250, weightKg = 75.0, appVersion = "1.2.3"),
        )
        val event = RideEvent(RideEventType.PAUSED, recordedAtMs = 1_000, reason = "rider")
        database.sessions().record(sessionId, event)
        val backup = snapshot()
        database.sessions().delete(sessionId)

        stage(backup)
        reopen()

        assertEquals("1.2.3", database.sessions().find(sessionId)?.appVersion)
        assertEquals(listOf(event), database.sessions().recordedEvents(sessionId))
    }

    @Test
    fun `a restored backup never turns a network map on`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0, onlineMap = true, topoMap = true), epochDay = 0)
        val backup = snapshot()

        stage(backup)
        reopen()
        val settings = database.riderSettings().observe().first()

        assertEquals(250, settings?.ftpWatts)
        assertEquals(false, settings?.onlineMap)
        assertEquals(false, settings?.topoMap)
    }

    @Test
    fun `backups of every schema version are restored`() = runBlocking {
        for (version in 1..TrainingDatabase.SCHEMA_VERSION) {
            stage(databaseOfVersion(version, ftp = 200 + version))
            reopen()

            assertEquals(200 + version, ftp(), "version $version")
        }
    }

    @Test
    fun `a file that is no database is rejected`() = runBlocking {
        assertRejected(Problem.BACKUP_FOREIGN, File(context.cacheDir, "text.db").apply { writeText("not a database") })
    }

    @Test
    fun `a damaged backup is rejected`() = runBlocking {
        val backup = backupWithFtp(250)
        backup.writeBytes(backup.readBytes().copyOf(backup.length().toInt() / 2))

        assertRejected(null, backup)
    }

    @Test
    fun `a backup of a newer app is rejected`() = runBlocking {
        val backup = backupWithFtp(250)
        edit(backup) { it.version = TrainingDatabase.SCHEMA_VERSION + 1 }

        assertRejected(Problem.BACKUP_UNSUPPORTED, backup)
    }

    @Test
    fun `another app's database that looks alike is rejected`() = runBlocking {
        val foreign = File(context.cacheDir, "foreign.db")
        edit(foreign) {
            it.execSQL("CREATE TABLE rider_settings (ftp_watts INTEGER)")
            it.version = 5
        }

        assertRejected(Problem.BACKUP_DAMAGED, foreign)
    }

    @Test
    fun `a backup that a migration cannot handle is rejected`() = runBlocking {
        val backup = databaseOfVersion(11, ftp = 250)
        edit(backup) { it.execSQL("DROP TABLE sessions") }

        assertRejected(Problem.BACKUP_DAMAGED, backup)
    }

    @Test
    fun `a swap that fails keeps the old data, also what was not yet checkpointed`() = runBlocking {
        val backup = backupWithFtp(250)
        saveFtp(300)
        stage(backup)
        closeUncleanly()

        StagedRestore(context) { from, to ->
            if (from.name == "restore-staged.db") throw IOException("disk says no")
            check(from.renameTo(to))
        }.applyTo(live)
        database = TrainingDatabase.open(context)

        assertEquals(300, ftp())
        saveFtp(310)
        reopen()
        assertEquals(310, ftp(), "a failed restore is not tried again over newer data")
    }

    @Test
    fun `a swap cut off by the end of the process is completed at the next start`() = runBlocking {
        val backup = backupWithFtp(250)
        saveFtp(300)
        stage(backup)
        database.close()

        assertFailsWith<Error> {
            StagedRestore(context) { from, to ->
                if (from.name == "restore-staged.db") throw Error("process died")
                check(from.renameTo(to))
            }.applyTo(live)
        }
        database = TrainingDatabase.open(context)

        assertEquals(250, ftp())
    }

    @Test
    fun `nothing of an unclean old database reaches the restored one`() = runBlocking {
        val backup = backupWithFtp(250)
        saveFtp(300)
        stage(backup)
        closeUncleanly()

        database = TrainingDatabase.open(context)

        assertEquals(250, ftp())
        assertEquals(emptyList(), live.parentFile?.list().orEmpty().filter { "previous" in it || "restore" in it && !it.endsWith(".lck") })
    }

    @Test
    fun `two restores at once do not mix their files`() = runBlocking {
        val first = backupWithFtp(250, padding = 2_000_000).readBytes()
        val second = backupWithFtp(260).readBytes()
        val isHalfRead = CountDownLatch(1)
        val mayGoOn = CountDownLatch(1)
        val slow = object : FilterInputStream(first.inputStream()) {
            private var read = 0

            override fun read(buffer: ByteArray, off: Int, len: Int): Int {
                if (read >= first.size / 2) {
                    isHalfRead.countDown()
                    mayGoOn.await(10, TimeUnit.SECONDS)
                }
                return super.read(buffer, off, len).also { if (it > 0) read += it }
            }
        }

        val earlier = async(Dispatchers.IO) { runCatching { stage(slow) } }
        isHalfRead.await(10, TimeUnit.SECONDS)
        val later = async(Dispatchers.IO) { runCatching { stage(second.inputStream()) } }
        withTimeoutOrNull(2_000) { later.join() }
        mayGoOn.countDown()

        earlier.await().getOrThrow()
        later.await().getOrThrow()
        reopen()
        assertEquals(260, ftp())
    }

    @Test
    fun `two exports at once both write a complete backup`() = runBlocking {
        saveFtp(250)
        val provider = Robolectric.buildContentProvider(SlowDocuments::class.java).create("documents").get()
        val backup = DatabaseBackup(context, database)

        val slow = async(Dispatchers.IO) { runCatching { backup.exportTo(Uri.parse("content://documents/slow")) } }
        provider.isOpening.await(10, TimeUnit.SECONDS)
        backup.exportTo(Uri.parse("content://documents/fast"))
        provider.mayOpen.countDown()

        slow.await().getOrThrow()
        for (name in listOf("slow", "fast")) {
            stage(File(context.cacheDir, name))
            reopen()
            assertEquals(250, ftp(), name)
        }
        assertEquals(emptyList(), context.cacheDir.list().orEmpty().filter { it.startsWith("backup-snapshot") })
    }

    @Test
    fun `a backup that cannot be closed is reported and not restored`() = runBlocking {
        val uri = Uri.parse("content://documents/unclosable")
        val bytes = backupWithFtp(250).readBytes()
        shadowOf(context.contentResolver).registerInputStream(
            uri,
            object : FilterInputStream(bytes.inputStream()) {
                override fun close() = throw IOException("provider gone")
            },
        )
        saveFtp(300)

        assertFailsWith<IOException> { DatabaseBackup(context, database).stageRestoreFrom(uri) }
        reopen()

        assertEquals(300, ftp())
    }

    @Test
    fun `a full or failing disk is not reported as a damaged backup`() = runBlocking {
        val backup = backupWithFtp(250)
        saveFtp(300)

        for (failure in listOf(SQLiteFullException("full"), SQLiteDiskIOException("disk I/O error"))) {
            val reported = assertFailsWith<IOException> {
                backup.inputStream().use { StagedRestore(context, driver = driverFailingWith(failure)).stage(it) }
            }
            assertFalse(reported is InvalidBackupException, "$failure was reported as $reported")
        }
        reopen()

        assertEquals(300, ftp())
    }

    @Test
    fun `a staged backup is on disk before it takes its place`() = runBlocking {
        val backup = backupWithFtp(250)
        val steps = mutableListOf<String>()

        val restore = StagedRestore(context, sync = { steps += "synced ${it.channel.size()}" }) { from, to ->
            steps += "moved"
            check(from.renameTo(to))
        }
        backup.inputStream().use { restore.stage(it) }

        assertEquals(listOf("synced ${backup.length()}", "moved"), steps)
    }

    @Test
    fun `a snapshot that SQLite cannot write is a file error`() = runBlocking {
        val unwritable = File(context.cacheDir, "missing/snapshot.db")

        assertFailsWith<IOException> { DatabaseBackup(context, database).writeSnapshot(unwritable) }
        Unit
    }

    private fun driverFailingWith(failure: SQLException): SQLiteDriver {
        val driver = AndroidSQLiteDriver()
        return object : SQLiteDriver by driver {
            override fun open(fileName: String): SQLiteConnection {
                val connection = driver.open(fileName)
                return object : SQLiteConnection by connection {
                    override fun prepare(sql: String) =
                        if (sql.startsWith("UPDATE rider_settings")) throw failure else connection.prepare(sql)
                }
            }
        }
    }

    private suspend fun stage(backup: InputStream) = StagedRestore(context).stage(backup)

    private suspend fun stage(backup: File) = backup.inputStream().use { stage(it) }

    private suspend fun assertRejected(problem: Problem?, backup: File) {
        saveFtp(300)

        val rejection = assertFailsWith<InvalidBackupException> { stage(backup) }
        reopen()

        problem?.let { assertEquals(it, rejection.problem) }
        assertEquals(300, ftp())
    }

    private fun reopen() {
        database.close()
        database = TrainingDatabase.open(context)
    }

    private suspend fun saveFtp(watts: Int) =
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = watts, weightKg = 75.0), epochDay = 0)

    private suspend fun ftp(): Int? = database.riderSettings().observe().first()?.ftpWatts

    private suspend fun snapshot(): File {
        val snapshot = File.createTempFile("test-backup", ".db", context.cacheDir)
        DatabaseBackup(context, database).writeSnapshot(snapshot)
        return snapshot
    }

    private suspend fun backupWithFtp(watts: Int, padding: Int = 0): File {
        saveFtp(watts)
        val backup = snapshot()
        if (padding > 0) {
            edit(backup) {
                it.execSQL("CREATE TABLE padding (bytes BLOB)")
                it.execSQL("INSERT INTO padding VALUES (zeroblob($padding))")
            }
        }
        return backup
    }

    /** Closes the database but leaves its latest changes in the write-ahead log, as a killed process does. */
    private suspend fun closeUncleanly() {
        val files = listOf("", "-wal", "-shm").map { File(live.path + it) }
        val contents = files.map { it.takeIf(File::exists)?.readBytes() }
        check(contents[1]?.isNotEmpty() == true) { "There is no write-ahead log to keep" }
        database.close()
        files.zip(contents).forEach { (file, bytes) -> bytes?.let(file::writeBytes) }
    }

    private fun edit(file: File, change: (SQLiteDatabase) -> Unit) =
        SQLiteDatabase.openOrCreateDatabase(file, null).use(change)

    /** A database as the app of that schema [version] created it, holding only the rider's settings. */
    private fun databaseOfVersion(version: Int, ftp: Int): File {
        val json = File("schemas/${TrainingDatabase::class.java.name}/$version.json").readText()
        val schema = JSONObject(json).getJSONObject("database")
        val tables = schema.getJSONArray("entities").let { array -> List(array.length(), array::getJSONObject) }
        val setup = schema.getJSONArray("setupQueries").let { array -> List(array.length(), array::getString) }
        val file = File(context.cacheDir, "version-$version.db").apply { delete() }
        edit(file) { database ->
            tables.forEach { table ->
                val name = table.getString("tableName")
                fun sql(template: String) = template.replace("\${TABLE_NAME}", name)
                database.execSQL(sql(table.getString("createSql")))
                table.optJSONArray("indices")?.let { indices ->
                    repeat(indices.length()) { database.execSQL(sql(indices.getJSONObject(it).getString("createSql"))) }
                }
            }
            setup.forEach(database::execSQL)
            val settings = tables.first { it.getString("tableName") == "rider_settings" }.getJSONArray("fields")
            val values = ContentValues()
            repeat(settings.length()) {
                val field = settings.getJSONObject(it)
                if (field.optBoolean("notNull")) {
                    val column = field.getString("columnName")
                    if (field.getString("affinity") == "TEXT") values.put(column, "FTP") else values.put(column, 1)
                }
            }
            values.put("ftp_watts", ftp)
            database.insertOrThrow("rider_settings", null, values)
            database.version = version
        }
        return file
    }

    /** Writes into the cache. Opening the document named "slow" waits until [mayOpen]. */
    class SlowDocuments : ContentProvider() {
        val isOpening = CountDownLatch(1)
        val mayOpen = CountDownLatch(1)

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val name = requireNotNull(uri.lastPathSegment)
            if (name == "slow") {
                isOpening.countDown()
                mayOpen.await(10, TimeUnit.SECONDS)
            }
            val file = File(requireNotNull(context).cacheDir, name)
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        override fun onCreate() = true

        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
