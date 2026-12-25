package io.github.tobiwan88.biketrainer.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.storage.backup.DatabaseBackup
import io.github.tobiwan88.biketrainer.storage.backup.InvalidBackupException
import io.github.tobiwan88.biketrainer.storage.backup.StagedRestore
import io.github.tobiwan88.biketrainer.storage.route.add
import io.github.tobiwan88.biketrainer.storage.route.load
import io.github.tobiwan88.biketrainer.storage.session.AddedRide
import io.github.tobiwan88.biketrainer.storage.session.SampleEntity
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutStepEntity
import io.github.tobiwan88.biketrainer.storage.workout.add
import io.github.tobiwan88.biketrainer.storage.workout.load
import io.github.tobiwan88.biketrainer.storage.workout.update
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainingDatabaseTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var database = TrainingDatabase.open(context)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `deleting a session deletes its samples`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        database.sessions().insert(sample(sessionId))

        database.sessions().delete(sessionId)

        assertEquals(emptyList(), database.sessions().samples(sessionId))
    }

    @Test
    fun `deleting a workout keeps the ridden session`() = runBlocking {
        val workoutId = database.workouts().insertWithSteps(
            WorkoutEntity(name = "Sweet spot", importedAtMs = 0),
            listOf(WorkoutStepEntity(workoutId = 0, stepIndex = 0, durationMs = 600_000, 88.0, 88.0)),
        )
        val sessionId = database.sessions().insert(session(workoutId))

        database.workouts().delete(workoutId)

        assertNull(assertNotNull(database.sessions().find(sessionId)).workoutId)
    }

    @Test
    fun `open sessions end at their last sample and empty ones disappear`() = runBlocking {
        val interrupted = database.sessions().insert(session())
        val empty = database.sessions().insert(session())
        database.sessions().insert(sample(interrupted))

        database.sessions().closeOpenSessions()

        assertEquals(1_000, database.sessions().find(interrupted)?.endedAtMs)
        assertNull(database.sessions().find(empty))
    }

    @Test
    fun `a ride is stored only once, however its times were rounded`() = runBlocking {
        val recorded = session().copy(startedAtMs = 0, endedAtMs = 3_600_500)
        val first = database.sessions().addUnlessPresent(recorded, listOf(RideSample(1_000, powerWatts = 200)))
        val exported = session().copy(startedAtMs = 60_000, endedAtMs = 3_600_000, imported = true)

        val second = database.sessions().addUnlessPresent(exported, listOf(RideSample(61_000, powerWatts = 200)))

        assertEquals(AddedRide(first.sessionId, isNew = false), second)
        assertEquals(1, database.sessions().observeFinished().first().size)
        assertEquals(1, database.sessions().samples(first.sessionId).size)
    }

    @Test
    fun `rides that follow or barely overlap each other are both kept`() = runBlocking {
        database.sessions().addUnlessPresent(session().copy(startedAtMs = 0, endedAtMs = 3_600_000), emptyList())

        val next = database.sessions().addUnlessPresent(
            session().copy(startedAtMs = 3_600_000, endedAtMs = 7_200_000),
            emptyList(),
        )
        val overlapping = database.sessions().addUnlessPresent(
            session().copy(startedAtMs = 7_000_000, endedAtMs = 10_000_000),
            emptyList(),
        )

        assertEquals(true, next.isNew)
        assertEquals(true, overlapping.isNew)
    }

    @Test
    fun `a database from before the import keeps its rides as recorded ones`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        database.close()
        downgrade(version = 4, VERSION_4_HASH, "sessions" to "imported")

        database = TrainingDatabase.open(context)

        assertEquals(false, database.sessions().find(sessionId)?.imported)
    }

    @Test
    fun `workouts and routes survive a round trip`() = runBlocking {
        val workout = Workout(
            "Mixed",
            listOf(WorkoutStep(5.minutes, StepTarget.FtpPercent(50.0, 75.0)), WorkoutStep(1.minutes, StepTarget.FreeRide)),
        )
        val route = Route("Hill", listOf(RoutePoint(47.0, 8.0, 0.0, 400.0), RoutePoint(47.1, 8.0, 100.0, 410.0)))

        assertEquals(workout, database.workouts().load(database.workouts().add(workout, importedAtMs = 0)))
        assertEquals(route, database.routes().load(database.routes().add(route, importedAtMs = 0)))
    }

    @Test
    fun `editing a workout replaces its steps and keeps its rides`() = runBlocking {
        val before = Workout("Old", List(3) { WorkoutStep(5.minutes, StepTarget.FtpPercent(60.0)) })
        val after = Workout("New", listOf(WorkoutStep(1.minutes, StepTarget.FreeRide)))
        val workoutId = database.workouts().add(before, importedAtMs = 0)
        val sessionId = database.sessions().insert(session(workoutId))

        database.workouts().update(workoutId, after)

        assertEquals(after, database.workouts().load(workoutId))
        assertEquals(workoutId, database.sessions().find(sessionId)?.workoutId)
    }

    @Test
    fun `staged backup replaces the data on next open`() = runBlocking {
        val backup = File(context.cacheDir, "backup.db")
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0))
        DatabaseBackup(context, database).writeSnapshot(backup)
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 300, weightKg = 75.0))

        backup.inputStream().use(StagedRestore(context)::stage)
        assertEquals(300, database.riderSettings().observe().first()?.ftpWatts)
        database.close()
        database = TrainingDatabase.open(context)

        assertEquals(250, database.riderSettings().observe().first()?.ftpWatts)
    }

    @Test
    fun `a restored backup never turns the online map on`() = runBlocking {
        val backup = File(context.cacheDir, "backup.db")
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0, onlineMap = true))
        DatabaseBackup(context, database).writeSnapshot(backup)

        backup.inputStream().use(StagedRestore(context)::stage)
        database.close()
        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(250, settings?.ftpWatts)
        assertEquals(false, settings?.onlineMap)
    }

    @Test
    fun `foreign file is rejected and leaves the data untouched`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0))

        assertFailsWith<InvalidBackupException> { StagedRestore(context).stage("not a database".byteInputStream()) }
        database.close()
        database = TrainingDatabase.open(context)

        assertEquals(250, database.riderSettings().observe().first()?.ftpWatts)
    }

    @Test
    fun `a database from before the sound setting keeps its data and beeps`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false))
        database.close()
        downgrade(version = 2, VERSION_2_HASH, *SETTINGS_SINCE_2, "sessions" to "imported")

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(260, settings?.ftpWatts)
        assertEquals(true, settings?.intervalSounds)
    }

    @Test
    fun `a database from before the online map keeps its data and stays offline`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false))
        database.close()
        downgrade(version = 3, VERSION_3_HASH, "rider_settings" to "online_map", "sessions" to "imported")

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(false, settings?.intervalSounds)
        assertEquals(false, settings?.onlineMap)
    }

    private fun downgrade(version: Int, identityHash: String, vararg addedColumns: Pair<String, String>) {
        val path = context.getDatabasePath("training.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use {
            addedColumns.forEach { (table, column) -> it.execSQL("ALTER TABLE $table DROP COLUMN $column") }
            it.execSQL("UPDATE room_master_table SET identity_hash = '$identityHash'")
            it.version = version
        }
    }

    private fun session(workoutId: Long? = null) =
        SessionEntity(title = "Ride", startedAtMs = 0, workoutId = workoutId, ftpWatts = 250, weightKg = 75.0)

    private fun sample(sessionId: Long) = SampleEntity(sessionId, 1_000, 200, 200, 90.0, 140, 30.0, 8.3, null)
}

private const val VERSION_2_HASH = "e0286b7b6fa7c2faae0cd479b90cc925"
private const val VERSION_3_HASH = "529db4b5ef9c43673a03fb4e8b4b4019"
private const val VERSION_4_HASH = "baa10b8b8c2467e1c3ee825b655ef663"
private val SETTINGS_SINCE_2 = arrayOf("rider_settings" to "online_map", "rider_settings" to "interval_sounds")
