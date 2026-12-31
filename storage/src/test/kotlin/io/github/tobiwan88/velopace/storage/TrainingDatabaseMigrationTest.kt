package io.github.tobiwan88.velopace.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.storage.adaptation.observeAdaptation
import io.github.tobiwan88.velopace.storage.plan.observePlan
import io.github.tobiwan88.velopace.storage.plan.savePlan
import io.github.tobiwan88.velopace.storage.route.add
import io.github.tobiwan88.velopace.storage.session.observeBestWatts
import io.github.tobiwan88.velopace.storage.session.observeRecords
import io.github.tobiwan88.velopace.storage.session.record
import io.github.tobiwan88.velopace.storage.session.recordedEvents
import io.github.tobiwan88.velopace.storage.session.summarizeFinishedRides
import io.github.tobiwan88.velopace.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.storage.settings.observeSettings
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.storage.workout.add
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Databases of earlier versions, made by taking the current one apart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainingDatabaseMigrationTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private var database = TrainingDatabase.open(context)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a database from before the import keeps its rides as recorded ones`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        database.close()
        downgrade(version = 4, VERSION_4_HASH, "sessions" to "imported")

        database = TrainingDatabase.open(context)

        assertEquals(false, database.sessions().find(sessionId)?.imported)
    }

    @Test
    fun `a database from before the sound setting keeps its data and beeps`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false), epochDay = 0)
        database.close()
        downgrade(version = 2, VERSION_2_HASH, *SETTINGS_SINCE_2, "sessions" to "imported")

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(260, settings?.ftpWatts)
        assertEquals(true, settings?.intervalSounds)
    }

    @Test
    fun `a database from before the online map keeps its data and stays offline`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false), epochDay = 0)
        database.close()
        downgrade(version = 3, VERSION_3_HASH, "rider_settings" to "online_map", "sessions" to "imported")

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(false, settings?.intervalSounds)
        assertEquals(false, settings?.onlineMap)
    }

    @Test
    fun `a database from before the history takes the FTP of its recorded rides`() = runBlocking {
        val day = LocalDate.of(2025, 3, 10)
        fun at(days: Long) = day.plusDays(days).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        database.sessions().insert(session().copy(startedAtMs = at(0), ftpWatts = 200))
        database.sessions().insert(session().copy(startedAtMs = at(1), ftpWatts = 200))
        database.sessions().insert(session().copy(startedAtMs = at(2), ftpWatts = 300, imported = true))
        database.sessions().insert(session().copy(startedAtMs = at(7), ftpWatts = 215))
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 225, weightKg = 75.0), epochDay = 0)
        database.close()
        downgrade(version = 5, VERSION_5_HASH)

        database = TrainingDatabase.open(context)

        assertEquals(
            listOf(FtpChange(day, 200), FtpChange(day.plusDays(7), 215), FtpChange(LocalDate.now(), 225)),
            database.riderSettings().observeFtpHistory().first(),
        )
        assertEquals(225, database.riderSettings().observe().first()?.ftpWatts)
    }

    @Test
    fun `a database from before the training plan keeps its data and has none`(): Unit = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 230, weightKg = 75.0))
        val sessionId = database.sessions().insert(session())
        database.close()
        downgrade(version = 6, VERSION_6_HASH)

        database = TrainingDatabase.open(context)

        assertNull(database.trainingPlan().observePlan().first())
        assertEquals(230, database.riderSettings().observe().first()?.ftpWatts)
        assertNotNull(database.sessions().find(sessionId))
    }

    @Test
    fun `a plan from before it kept its settings takes them over and ride stats are computed again`() = runBlocking {
        val settings = RiderSettings(230, 75.0, goal = TrainingGoal.FITNESS, ridesPerWeek = 4, minutesPerRide = 90)
        database.riderSettings().saveSettings(settings)
        val start = LocalDate.of(2027, 1, 6)
        database.trainingPlan().savePlan(TrainingPlan.of(RiderSettings(230, 75.0), start, weeks = 6))
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 59_000))
        database.sessions().insert(List(60) { sample(sessionId).copy(recordedAtMs = it * 1000L, powerWatts = 250) })
        database.sessions().summarizeFinishedRides()
        database.close()
        val planSettings = listOf("goal", "rides_per_week", "minutes_per_ride").map { "training_plan" to it }
        downgrade(version = 7, VERSION_7_HASH, *planSettings.toTypedArray())

        database = TrainingDatabase.open(context)

        assertEquals(TrainingPlan.of(settings, start, weeks = 6), database.trainingPlan().observePlan().first())
        assertEquals(emptyList(), database.sessions().observeRidingTimes().first())
        assertEquals(emptyMap(), database.sessions().observeBestWatts().first())

        database.sessions().summarizeFinishedRides()

        assertEquals(250, database.sessions().observeBestWatts().first()[1.minutes])
        assertEquals(60, database.sessions().observeRides(minimumMs = 0).first().single().hardSeconds)
    }

    @Test
    fun `a database from before the proposals keeps its data and computes its ride stats again`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 230, weightKg = 75.0))
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 599_000))
        database.sessions().insert(
            List(600) { sample(sessionId).copy(recordedAtMs = it * 1000L, powerWatts = if (it == 300) 3000 else 200) },
        )
        database.sessions().summarizeFinishedRides()
        database.close()
        downgrade(version = 8, VERSION_8_HASH)

        database = TrainingDatabase.open(context)

        assertEquals(Adaptation(), database.adaptation().observeAdaptation().first())
        assertEquals(230, database.riderSettings().observe().first()?.ftpWatts)
        assertEquals(emptyMap(), database.sessions().observeBestWatts().first())

        database.sessions().summarizeFinishedRides()

        assertEquals(200, database.sessions().observeBestWatts().first()[5.seconds])
    }

    @Test
    fun `a database from before the simulator mark keeps its rides as real ones`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 599_000))
        database.close()
        downgrade(version = 9, VERSION_9_HASH)

        database = TrainingDatabase.open(context)

        assertEquals(false, database.sessions().find(sessionId)?.simulated)
        assertEquals(1, database.sessions().observeRides(minimumMs = 0).first().size)
    }

    @Test
    fun `a database from before the comfort cues keeps its data and reminds without a heart rate notice`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false), epochDay = 0)
        database.close()
        downgrade(version = 10, VERSION_10_HASH)

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observeSettings().first()

        assertEquals(RiderSettings(ftpWatts = 260, weightKg = 75.0, intervalSounds = false), settings)
    }

    @Test
    fun `a database from before the folders keeps its workouts outside any`() = runBlocking {
        val workout = Workout("Openers", listOf(WorkoutStep(1.minutes, StepTarget.FreeRide)))
        val workoutId = database.workouts().add(workout, importedAtMs = 0)
        database.close()
        downgrade(version = 11, VERSION_11_HASH)

        database = TrainingDatabase.open(context)

        assertEquals(workout, database.stored(workoutId).workout)
        assertNull(database.stored(workoutId).folder)
    }

    @Test
    fun `a database from before the topo view keeps the online map but asks no further server`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, onlineMap = true), epochDay = 0)
        database.close()
        downgrade(version = 12, VERSION_12_HASH)

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(true, settings?.onlineMap)
        assertEquals(false, settings?.topoMap)
    }

    @Test
    fun `a database from before the ride events keeps its rides without any`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, topoMap = true), epochDay = 0)
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 599_000))
        database.sessions().insert(sample(sessionId))
        database.close()
        downgrade(version = 13, VERSION_13_HASH)

        database = TrainingDatabase.open(context)

        assertNull(database.sessions().find(sessionId)?.appVersion)
        assertEquals(1, database.sessions().samples(sessionId).size)
        assertEquals(emptyList(), database.sessions().recordedEvents(sessionId))
        assertEquals(true, database.riderSettings().observe().first()?.topoMap)

        database.sessions().record(sessionId, RideEvent(RideEventType.PAUSED, recordedAtMs = 1_000))

        assertEquals(1, database.sessions().recordedEvents(sessionId).size)
    }

    @Test
    fun `a database from before the test results keeps its FTP tests as not completed`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 599_000, ftpTest = "RAMP"))
        database.close()
        downgrade(version = 14, VERSION_14_HASH)

        database = TrainingDatabase.open(context)

        assertEquals(false, database.sessions().find(sessionId)?.ftpTestCompleted)

        database.sessions().completeFtpTest(sessionId)

        assertEquals(true, database.sessions().find(sessionId)?.ftpTestCompleted)
    }

    @Test
    fun `existing rides accept private notes after migration`() = runBlocking {
        val id = database.sessions().insert(session().copy(ftpTestCompleted = true))
        database.close()
        downgrade(15, "2130a2260b4ea5db8e377c84073fe5c7")
        database = TrainingDatabase.open(context)
        val sessions = database.sessions()
        assertEquals(true, sessions.find(id)?.ftpTestCompleted)
        assertEquals(null, sessions.find(id)?.note)
        assertNull(sessions.find(id)?.difficulty)
        assertNull(sessions.find(id)?.limiter)
        sessions.setDifficulty(id, RideDifficulty.JUST_RIGHT)
        sessions.setLimiter(id, RideLimiter.TIME)
        assertEquals(RideDifficulty.JUST_RIGHT, sessions.find(id)?.difficulty)
        assertEquals(RideLimiter.TIME, sessions.find(id)?.limiter)
        sessions.saveNote(id, "Felt strong")
        assertEquals("Felt strong", sessions.find(id)?.note)
        sessions.saveNote(id, null)
        assertEquals(null, sessions.find(id)?.note)
    }

    @Test
    fun `version 16 keeps notes and recomputes load before applying feedback`() = runBlocking {
        val id = database.sessions().insert(session().copy(endedAtMs = 599_000, note = "Out of time"))
        database.sessions().insert(List(600) { sample(id).copy(recordedAtMs = it * 1000L, powerWatts = 200) })
        database.sessions().summarizeFinishedRides()
        database.close()
        downgrade(16, "d0c793bc09f0c60718a3ade1fe5b5be0")
        database = TrainingDatabase.open(context)
        val sessions = database.sessions()
        assertEquals("Out of time", sessions.find(id)?.note)
        assertEquals(emptyMap(), sessions.observeBestWatts().first())
        sessions.summarizeFinishedRides()
        sessions.setDifficulty(id, RideDifficulty.JUST_RIGHT)
        sessions.setLimiter(id, RideLimiter.TIME)
        val record = sessions.observeRecords(0).first().single()
        assertEquals(true, (record.trainingLoad ?: 0) > 0)
        assertEquals(RideDifficulty.JUST_RIGHT, record.difficulty)
        assertEquals(RideLimiter.TIME, record.limiter)
        sessions.setLimiter(id, null)
        assertNull(sessions.observeRecords(0).first().single().limiter)
    }

    private fun downgrade(version: Int, identityHash: String, vararg addedColumns: Pair<String, String>) {
        val path = context.getDatabasePath("training.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("DROP TABLE training_calendar")
            it.execSQL("ALTER TABLE sessions DROP COLUMN difficulty")
            it.execSQL("ALTER TABLE sessions DROP COLUMN limiter")
            it.execSQL("ALTER TABLE ride_stats DROP COLUMN training_load")
            if (version < 16) it.execSQL("ALTER TABLE sessions DROP COLUMN note")
            if (version < 15) it.execSQL("ALTER TABLE sessions DROP COLUMN ftp_test_completed")
            if (version < 14) {
                it.execSQL("DROP TABLE ride_events")
                it.execSQL("ALTER TABLE sessions DROP COLUMN app_version")
            }
            if (version < 13) it.execSQL("ALTER TABLE rider_settings DROP COLUMN topo_map")
            if (version < 12) it.execSQL("ALTER TABLE workouts DROP COLUMN folder")
            if (version < 11) COMFORT_COLUMNS.forEach { column -> it.execSQL("ALTER TABLE rider_settings DROP COLUMN $column") }
            if (version < 10) it.execSQL("ALTER TABLE sessions DROP COLUMN simulated")
            if (version < 9) TABLES_SINCE_8.forEach { table -> it.execSQL("DROP TABLE $table") }
            if (version < 7) it.execSQL("DROP TABLE training_plan")
            if (version < 6) TABLES_SINCE_5.forEach { table -> it.execSQL("DROP TABLE $table") }
            addedColumns.forEach { (table, column) -> it.execSQL("ALTER TABLE $table DROP COLUMN $column") }
            it.execSQL("UPDATE room_master_table SET identity_hash = '$identityHash'")
            it.version = version
        }
    }
}

private const val VERSION_2_HASH = "e0286b7b6fa7c2faae0cd479b90cc925"
private const val VERSION_3_HASH = "529db4b5ef9c43673a03fb4e8b4b4019"
private const val VERSION_4_HASH = "baa10b8b8c2467e1c3ee825b655ef663"
private const val VERSION_5_HASH = "aefc2bc73abaade50ba3526bb0d26b20"
private const val VERSION_6_HASH = "cfee93f010acb6f1b2ce23a2fac60d22"
private const val VERSION_7_HASH = "34609d692b091c7406dd7245f1c0249c"
private const val VERSION_8_HASH = "131c8716cc6165a799022d6463b7a77e"
private const val VERSION_9_HASH = "2dfe531d8ea835aa17d87155f8159953"
private const val VERSION_10_HASH = "3fe3251be341d2d6590736f8efb978dd"
private const val VERSION_11_HASH = "bd712d6dc6911bdb13a970de825c76c2"
private const val VERSION_12_HASH = "96b99abfd4e31e670c5f84c1f5107f6f"
private const val VERSION_13_HASH = "4faf354bd820e9584f4bfdd79a421cf6"
private const val VERSION_14_HASH = "390abeb044d0944da85f9d05bc0138e9"
private val COMFORT_COLUMNS =
    listOf("drink_reminder_minutes", "fan_reminder", "reminder_sounds", "max_heart_rate", "birth_year")
private val TABLES_SINCE_8 = listOf("workout_outcomes", "adaptation", "answered_proposals")
private val TABLES_SINCE_5 = listOf("ride_stats", "best_efforts", "ftp_history")
private val SETTINGS_SINCE_2 = arrayOf("rider_settings" to "online_map", "rider_settings" to "interval_sounds")
