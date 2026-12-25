package io.github.tobiwan88.biketrainer.storage

import android.content.Context
import io.github.tobiwan88.biketrainer.storage.backup.DatabaseBackup
import io.github.tobiwan88.biketrainer.storage.backup.InvalidBackupException
import io.github.tobiwan88.biketrainer.storage.backup.StagedRestore
import io.github.tobiwan88.biketrainer.storage.session.SampleEntity
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutStepEntity
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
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
        database.sessions().insert(session(workoutId))

        database.workouts().delete(workoutId)

        assertNull(database.sessions().findUnfinished().single().workoutId)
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
    fun `foreign file is rejected and leaves the data untouched`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0))

        assertFailsWith<InvalidBackupException> { StagedRestore(context).stage("not a database".byteInputStream()) }
        database.close()
        database = TrainingDatabase.open(context)

        assertEquals(250, database.riderSettings().observe().first()?.ftpWatts)
    }

    private fun session(workoutId: Long? = null) =
        SessionEntity(title = "Ride", startedAtMs = 0, workoutId = workoutId, ftpWatts = 250, weightKg = 75.0)

    private fun sample(sessionId: Long) = SampleEntity(sessionId, 1_000, 200, 200, 90.0, 140, 30.0, 8.3, null)
}
