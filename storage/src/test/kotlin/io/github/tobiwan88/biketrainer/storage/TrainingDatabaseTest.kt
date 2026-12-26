package io.github.tobiwan88.biketrainer.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Comeback
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutOutcome
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.storage.adaptation.answer
import io.github.tobiwan88.biketrainer.storage.adaptation.observeAdaptation
import io.github.tobiwan88.biketrainer.storage.adaptation.saveAdaptation
import io.github.tobiwan88.biketrainer.storage.backup.DatabaseBackup
import io.github.tobiwan88.biketrainer.storage.backup.InvalidBackupException
import io.github.tobiwan88.biketrainer.storage.backup.StagedRestore
import io.github.tobiwan88.biketrainer.storage.plan.observePlan
import io.github.tobiwan88.biketrainer.storage.plan.savePlan
import io.github.tobiwan88.biketrainer.storage.route.add
import io.github.tobiwan88.biketrainer.storage.route.load
import io.github.tobiwan88.biketrainer.storage.session.AddedRide
import io.github.tobiwan88.biketrainer.storage.session.SampleEntity
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.session.observeBestWatts
import io.github.tobiwan88.biketrainer.storage.session.observeRecords
import io.github.tobiwan88.biketrainer.storage.session.profilePercents
import io.github.tobiwan88.biketrainer.storage.session.summarizeFinishedRides
import io.github.tobiwan88.biketrainer.storage.session.toEntity
import io.github.tobiwan88.biketrainer.storage.settings.CheckInEntity
import io.github.tobiwan88.biketrainer.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.biketrainer.storage.settings.observeFtpHistory
import io.github.tobiwan88.biketrainer.storage.settings.observeSettings
import io.github.tobiwan88.biketrainer.storage.settings.saveSettings
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutStepEntity
import io.github.tobiwan88.biketrainer.storage.workout.add
import io.github.tobiwan88.biketrainer.storage.workout.load
import io.github.tobiwan88.biketrainer.storage.workout.update
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
    fun `folders file workouts and lose none when renamed or deleted`() = runBlocking {
        val workout = Workout("Openers", listOf(WorkoutStep(1.minutes, StepTarget.FreeRide)))
        val first = database.workouts().add(workout, importedAtMs = 0)
        val second = database.workouts().add(workout, importedAtMs = 0)
        suspend fun folders() = listOf(first, second).map { database.workouts().find(it)?.folder }

        database.workouts().move(first, "Winter")
        database.workouts().move(second, "Race")
        assertEquals(listOf("Winter", "Race"), folders())

        database.workouts().update(first, workout.copy(name = "Edited"))
        database.workouts().moveAll("Winter", "Base")
        assertEquals(listOf("Base", "Race"), folders())

        database.workouts().moveAll("Base", null)
        assertEquals(listOf(null, "Race"), folders())
        assertEquals("Edited", database.workouts().load(first)?.name)

        database.workouts().move(second, null)
        assertEquals(listOf(null, null), folders())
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
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 250, weightKg = 75.0, onlineMap = true, topoMap = true))
        DatabaseBackup(context, database).writeSnapshot(backup)

        backup.inputStream().use(StagedRestore(context)::stage)
        database.close()
        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(250, settings?.ftpWatts)
        assertEquals(false, settings?.onlineMap)
        assertEquals(false, settings?.topoMap)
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

    @Test
    fun `finished rides get their stats once and lose them when deleted`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 59_000))
        database.sessions().insert(List(60) { sample(sessionId).copy(recordedAtMs = it * 1000L, powerWatts = 250) })
        database.sessions().insert(session())

        database.sessions().summarizeFinishedRides()
        database.sessions().summarizeFinishedRides()

        val row = database.sessions().observeFinished().first().single()
        assertEquals(List(48) { 100 }, row.profilePercents())
        assertEquals(60, database.sessions().observeRides(minimumMs = 0).first().single().hardSeconds)
        assertEquals(59_000, database.sessions().observeRidingTimes().first().single().ridingMs)
        assertEquals(250, database.sessions().observeBestWatts().first()[1.minutes])

        database.sessions().delete(sessionId)

        assertEquals(emptyList(), database.sessions().observeRidingTimes().first())
        assertEquals(emptyMap(), database.sessions().observeBestWatts().first())
    }

    @Test
    fun `best efforts come from the best ride for each window`() = runBlocking {
        val short = database.sessions().addUnlessPresent(
            session().copy(startedAtMs = 0, endedAtMs = 10_000),
            List(10) { RideSample(it * 1000L, powerWatts = 500) },
        )
        database.sessions().addUnlessPresent(
            session().copy(startedAtMs = 100_000, endedAtMs = 160_000, imported = true),
            List(60) { RideSample(100_000 + it * 1000L, powerWatts = 200) },
        )

        database.sessions().summarizeFinishedRides()

        val bests = database.sessions().observeBestWatts().first()
        assertEquals(true, short.isNew)
        assertEquals(500, bests[5.seconds])
        assertEquals(200, bests[30.seconds])
    }

    @Test
    fun `the FTP history holds one entry per day on which the FTP changed`() = runBlocking {
        val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)
        val monday = LocalDate.of(2026, 1, 5)
        database.riderSettings().saveSettings(settings, monday)
        database.riderSettings().saveSettings(settings.copy(intervalSounds = false), monday.plusDays(1))
        database.riderSettings().saveSettings(settings.copy(ftpWatts = 260), monday.plusDays(2))
        database.riderSettings().saveSettings(settings.copy(ftpWatts = 220), monday.plusDays(2))
        database.riderSettings().saveSettings(settings.copy(ftpWatts = 230), monday.plusDays(3))
        database.riderSettings().saveSettings(settings.copy(ftpWatts = 220), monday.plusDays(3))

        assertEquals(
            listOf(FtpChange(monday, 200), FtpChange(monday.plusDays(2), 220)),
            database.riderSettings().observeFtpHistory().first(),
        )
    }

    @Test
    fun `a database from before the history takes the FTP of its recorded rides`() = runBlocking {
        val day = LocalDate.of(2025, 3, 10)
        fun at(days: Long) = day.plusDays(days).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        database.sessions().insert(session().copy(startedAtMs = at(0), ftpWatts = 200))
        database.sessions().insert(session().copy(startedAtMs = at(1), ftpWatts = 200))
        database.sessions().insert(session().copy(startedAtMs = at(2), ftpWatts = 300, imported = true))
        database.sessions().insert(session().copy(startedAtMs = at(7), ftpWatts = 215))
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 225, weightKg = 75.0))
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
    fun `rides carry their title and whether they were an FTP test`() = runBlocking {
        database.sessions().insert(session().copy(title = "FTP ramp test", ftpTest = "RAMP", endedAtMs = 600_000))

        val ride = database.sessions().observeRides(minimumMs = 0).first().single()

        assertEquals("FTP ramp test", ride.title)
        assertEquals("RAMP", ride.ftpTest)
    }

    @Test
    fun `there is one training plan until it is stopped`() = runBlocking {
        val plan = TrainingPlan(LocalDate.of(2027, 1, 6), 4, TrainingGoal.FITNESS, ridesPerWeek = 2, minutesPerRide = 90)
        database.trainingPlan().savePlan(plan)
        database.trainingPlan().savePlan(plan.copy(start = plan.start.plusDays(3), weeks = 6))

        assertEquals(
            plan.copy(start = LocalDate.of(2027, 1, 9), weeks = 6),
            database.trainingPlan().observePlan().first(),
        )

        database.trainingPlan().delete()

        assertNull(database.trainingPlan().observePlan().first())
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
    fun `rides come with their best efforts and, for workouts, their outcome`() = runBlocking {
        val workout = database.sessions().insert(session().copy(title = "Threshold", endedAtMs = 59_000, effort = 8))
        database.sessions().insert(List(60) { sample(workout).copy(recordedAtMs = it * 1000L, powerWatts = 250) })
        val outdoor = session().copy(title = "Outdoor", startedAtMs = 100_000, endedAtMs = 159_000, imported = true)
        database.sessions().addUnlessPresent(outdoor, List(60) { RideSample(100_000 + it * 1000L, speedKph = 25.0) })
        val outcome = WorkoutOutcome(95, 24.minutes, 20.minutes, 1.minutes, 5)
        database.sessions().saveOutcome(outcome.toEntity(workout))
        database.sessions().saveOutcome(outcome.toEntity(sessionId = 999))
        database.sessions().summarizeFinishedRides()

        val records = database.sessions().observeRecords(sinceMs = 0).first().associateBy { it.title }

        assertEquals(outcome, records.getValue("Threshold").outcome)
        assertEquals(250, records.getValue("Threshold").bestWatts[30.seconds])
        assertEquals(8, records.getValue("Threshold").effort)
        assertNull(records.getValue("Outdoor").outcome)
        assertEquals(emptyMap(), records.getValue("Outdoor").bestWatts)
        assertEquals(true, records.getValue("Outdoor").isImported)
        assertEquals(listOf("Outdoor"), database.sessions().observeRecords(sinceMs = 50_000).first().map { it.title })

        database.sessions().delete(workout)

        assertEquals(listOf("Outdoor"), database.sessions().observeRecords(sinceMs = 0).first().map { it.title })
    }

    @Test
    fun `what the rider answered to proposals is kept`() = runBlocking {
        val day = LocalDate.of(2027, 1, 6)
        assertEquals(Adaptation(), database.adaptation().observeAdaptation().first())

        database.adaptation().saveAdaptation(Adaptation(95, day, Comeback(day.plusDays(1), 90)))
        database.adaptation().answer(ProposalKind.HARDER, day)
        database.adaptation().answer(ProposalKind.HARDER, day.plusDays(2))

        assertEquals(
            Adaptation(95, day, Comeback(day.plusDays(1), 90), mapOf(ProposalKind.HARDER to day.plusDays(2))),
            database.adaptation().observeAdaptation().first(),
        )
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
    fun `rides on the simulated trainer are no training`() = runBlocking {
        val simulated = database.sessions().insert(session().copy(endedAtMs = 599_000, simulated = true))
        database.sessions().insert(List(600) { sample(simulated).copy(recordedAtMs = it * 1000L) })
        database.sessions().summarizeFinishedRides()

        assertEquals(emptyList(), database.sessions().observeRides(minimumMs = 0).first())
        assertEquals(emptyList(), database.sessions().observeRecords(sinceMs = 0).first())
        assertEquals(1, database.sessions().observeFinished().first().size)
    }

    @Test
    fun `the last day the rider was ill is known`() = runBlocking {
        assertNull(database.checkIns().observeLastIllDay().first())

        database.checkIns().save(CheckInEntity(10, Condition.ILL.name))
        database.checkIns().save(CheckInEntity(12, Condition.ILL.name))
        database.checkIns().save(CheckInEntity(13, Condition.GOOD.name))

        assertEquals(12, database.checkIns().observeLastIllDay().first())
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
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, intervalSounds = false))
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

        assertEquals(workout, database.workouts().load(workoutId))
        assertNull(database.workouts().find(workoutId)?.folder)
    }

    @Test
    fun `a database from before the topo view keeps the online map but asks no further server`() = runBlocking {
        database.riderSettings().save(RiderSettingsEntity(ftpWatts = 260, weightKg = 75.0, onlineMap = true))
        database.close()
        downgrade(version = 12, VERSION_12_HASH)

        database = TrainingDatabase.open(context)
        val settings = database.riderSettings().observe().first()

        assertEquals(true, settings?.onlineMap)
        assertEquals(false, settings?.topoMap)
    }

    private fun downgrade(version: Int, identityHash: String, vararg addedColumns: Pair<String, String>) {
        val path = context.getDatabasePath("training.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("ALTER TABLE rider_settings DROP COLUMN topo_map")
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

    private fun session(workoutId: Long? = null) =
        SessionEntity(title = "Ride", startedAtMs = 0, workoutId = workoutId, ftpWatts = 250, weightKg = 75.0)

    private fun sample(sessionId: Long) = SampleEntity(sessionId, 1_000, 200, 200, 90.0, 140, 30.0, 8.3, null)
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
private val COMFORT_COLUMNS =
    listOf("drink_reminder_minutes", "fan_reminder", "reminder_sounds", "max_heart_rate", "birth_year")
private val TABLES_SINCE_8 = listOf("workout_outcomes", "adaptation", "answered_proposals")
private val TABLES_SINCE_5 = listOf("ride_stats", "best_efforts", "ftp_history")
private val SETTINGS_SINCE_2 = arrayOf("rider_settings" to "online_map", "rider_settings" to "interval_sounds")
