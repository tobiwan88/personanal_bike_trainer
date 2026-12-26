package io.github.tobiwan88.velopace.storage

import android.content.Context
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Comeback
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.storage.adaptation.answer
import io.github.tobiwan88.velopace.storage.adaptation.observeAdaptation
import io.github.tobiwan88.velopace.storage.adaptation.saveAdaptation
import io.github.tobiwan88.velopace.storage.plan.observePlan
import io.github.tobiwan88.velopace.storage.plan.savePlan
import io.github.tobiwan88.velopace.storage.route.add
import io.github.tobiwan88.velopace.storage.route.load
import io.github.tobiwan88.velopace.storage.session.AddedRide
import io.github.tobiwan88.velopace.storage.session.observeBestWatts
import io.github.tobiwan88.velopace.storage.session.observeRecords
import io.github.tobiwan88.velopace.storage.session.profilePercents
import io.github.tobiwan88.velopace.storage.session.record
import io.github.tobiwan88.velopace.storage.session.recordedEvents
import io.github.tobiwan88.velopace.storage.session.summarizeFinishedRides
import io.github.tobiwan88.velopace.storage.session.toEntity
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.storage.workout.StoredWorkout
import io.github.tobiwan88.velopace.storage.workout.WorkoutEntity
import io.github.tobiwan88.velopace.storage.workout.WorkoutStepEntity
import io.github.tobiwan88.velopace.storage.workout.add
import io.github.tobiwan88.velopace.storage.workout.observeWorkouts
import io.github.tobiwan88.velopace.storage.workout.update
import java.time.LocalDate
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainingDatabaseTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private var database = TrainingDatabase.open(context)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `workouts come by name, each with its own steps in order`() = runBlocking {
        val long = Workout("B", List(12) { WorkoutStep((it + 1).minutes, StepTarget.FtpPercent(50.0 + it)) })
        val short = Workout("A", listOf(WorkoutStep(5.minutes, StepTarget.FreeRide)))
        val first = database.workouts().add(long, importedAtMs = 0)
        val second = database.workouts().add(short, importedAtMs = 0)
        val namesake = database.workouts().add(long, importedAtMs = 0)

        assertEquals(
            listOf(
                StoredWorkout(second, null, short),
                StoredWorkout(first, null, long),
                StoredWorkout(namesake, null, long),
            ),
            database.workouts().observeWorkouts().first(),
        )
    }

    @Test
    fun `deleting a session deletes its samples`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        database.sessions().insert(sample(sessionId))

        database.sessions().delete(sessionId)

        assertEquals(emptyList(), database.sessions().samples(sessionId))
    }

    @Test
    fun `deleting a session deletes its events`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        database.sessions().record(sessionId, RideEvent(RideEventType.PAUSED, recordedAtMs = 1_000))

        database.sessions().delete(sessionId)

        assertEquals(emptyList(), database.sessions().recordedEvents(sessionId))
    }

    @Test
    fun `events come back as they were recorded, in their order`() = runBlocking {
        val sessionId = database.sessions().insert(session())
        val events = listOf(
            RideEvent(
                RideEventType.STEP_STARTED, 2_000, 1.seconds,
                step = 2, targetStartPercent = 60.0, targetEndPercent = 75.0, intensityPercent = 95,
            ),
            RideEvent(RideEventType.TRAINER_LOST, 1_000, 1.seconds, reason = "Link lost with status 8"),
        )

        events.forEach { database.sessions().record(sessionId, it) }

        assertEquals(events, database.sessions().recordedEvents(sessionId))
    }

    @Test
    fun `a recovered ride notes that it was not ended cleanly`() = runBlocking {
        val interrupted = database.sessions().insert(session())
        val empty = database.sessions().insert(session())
        val ended = database.sessions().insert(session().copy(endedAtMs = 1_000))
        database.sessions().insert(sample(interrupted))

        database.sessions().recoverOpenSessions()
        database.sessions().recoverOpenSessions()

        assertEquals(1_000, database.sessions().find(interrupted)?.endedAtMs)
        assertEquals(
            listOf(RideEvent(RideEventType.NOT_ENDED_CLEANLY, recordedAtMs = 1_000)),
            database.sessions().recordedEvents(interrupted),
        )
        assertEquals(emptyList(), database.sessions().recordedEvents(ended))
        assertNull(database.sessions().find(empty))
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
    fun `workouts and routes survive a round trip`() = runBlocking {
        val workout = Workout(
            "Mixed",
            listOf(WorkoutStep(5.minutes, StepTarget.FtpPercent(50.0, 75.0)), WorkoutStep(1.minutes, StepTarget.FreeRide)),
        )
        val route = Route("Hill", listOf(RoutePoint(47.0, 8.0, 0.0, 400.0), RoutePoint(47.1, 8.0, 100.0, 410.0)))

        assertEquals(workout, database.stored(database.workouts().add(workout, importedAtMs = 0)).workout)
        assertEquals(route, database.routes().load(database.routes().add(route, importedAtMs = 0)))
    }

    @Test
    fun `editing a workout replaces its steps and keeps its rides`() = runBlocking {
        val before = Workout("Old", List(3) { WorkoutStep(5.minutes, StepTarget.FtpPercent(60.0)) })
        val after = Workout("New", listOf(WorkoutStep(1.minutes, StepTarget.FreeRide)))
        val workoutId = database.workouts().add(before, importedAtMs = 0)
        val sessionId = database.sessions().insert(session(workoutId))

        database.workouts().update(workoutId, after)

        assertEquals(after, database.stored(workoutId).workout)
        assertEquals(workoutId, database.sessions().find(sessionId)?.workoutId)
    }

    @Test
    fun `folders file workouts and lose none when renamed or deleted`() = runBlocking {
        val workout = Workout("Openers", listOf(WorkoutStep(1.minutes, StepTarget.FreeRide)))
        val first = database.workouts().add(workout, importedAtMs = 0)
        val second = database.workouts().add(workout, importedAtMs = 0)
        suspend fun folders() = listOf(first, second).map { database.stored(it).folder }

        database.workouts().move(first, "Winter")
        database.workouts().move(second, "Race")
        assertEquals(listOf("Winter", "Race"), folders())

        database.workouts().update(first, workout.copy(name = "Edited"))
        database.workouts().moveAll("Winter", "Base")
        assertEquals(listOf("Base", "Race"), folders())

        database.workouts().moveAll("Base", null)
        assertEquals(listOf(null, "Race"), folders())
        assertEquals("Edited", database.stored(first).workout.name)

        database.workouts().move(second, null)
        assertEquals(listOf(null, null), folders())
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
    fun `a simulated ride stays in the history but not in riding time or best efforts`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 59_000, simulated = true))
        database.sessions().insert(List(60) { sample(sessionId).copy(recordedAtMs = it * 1000L, powerWatts = 400) })

        database.sessions().summarizeFinishedRides()

        assertEquals(sessionId, database.sessions().observeFinished().first().single().id)
        assertEquals(emptyList(), database.sessions().observeRidingTimes().first())
        assertEquals(emptyMap(), database.sessions().observeBestWatts().first())
    }

    @Test
    fun `an FTP test counts as one for proposals only once it was completed`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 59_000, ftpTest = "RAMP"))
        database.sessions().summarizeFinishedRides()
        suspend fun test() = database.sessions().observeRecords(sinceMs = 0).first().single().ftpTest

        assertNull(test())

        database.sessions().completeFtpTest(sessionId)

        assertEquals(FtpTest.RAMP, test())
    }

    @Test
    fun `the best efforts of a test end where its effort ended`() = runBlocking {
        val sessionId = database.sessions().insert(session().copy(endedAtMs = 180_000, ftpTest = "RAMP"))
        database.sessions().insert(
            List(180) { sample(sessionId).copy(recordedAtMs = it * 1000L, powerWatts = if (it < 120) 200 else 320) },
        )
        database.sessions().record(sessionId, RideEvent(RideEventType.TEST_EFFORT_ENDED, recordedAtMs = 119_500))
        database.sessions().completeFtpTest(sessionId)
        database.sessions().summarizeFinishedRides()

        val record = database.sessions().observeRecords(sinceMs = 0).first().single()

        assertEquals(200, record.testBestWatts[1.minutes])
        assertEquals(320, record.bestWatts[1.minutes])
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
}
