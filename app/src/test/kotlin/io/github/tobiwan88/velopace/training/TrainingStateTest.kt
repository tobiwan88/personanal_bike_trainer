package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Comeback
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import io.github.tobiwan88.velopace.storage.adaptation.saveAdaptation
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.summarizeFinishedRides
import io.github.tobiwan88.velopace.storage.session.toEntity
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.workout.plan.EventFocus
import io.github.tobiwan88.velopace.workout.plan.Reason
import io.github.tobiwan88.velopace.workout.plan.RideEventGoal
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainingStateTest {
    private val database = (RuntimeEnvironment.getApplication() as VeloPaceApplication).database
    private val monday = LocalDate.of(2027, 1, 4)

    @AfterTest
    fun close() = database.close()

    /** [ridingSeconds] of the 30 minutes on the bike were pedalled. */
    private suspend fun ride(
        day: LocalDate,
        title: String = "Ride",
        ridingSeconds: Int = 1800,
        outcome: WorkoutOutcome? = null,
    ) {
        val start = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val session = SessionEntity(
            title = title,
            startedAtMs = start,
            endedAtMs = start + 1_800_000,
            ftpWatts = 200,
            weightKg = 75.0,
        )
        val seconds = (0 until ridingSeconds) + 1800
        val samples = seconds.map { RideSample(start + it * 1000L, powerWatts = 100) }
        val id = database.sessions().addUnlessPresent(session, samples).sessionId
        outcome?.let { database.sessions().saveOutcome(it.toEntity(id)) }
        database.sessions().summarizeFinishedRides()
    }

    private suspend fun ReceiveChannel<TrainingState>.of(day: LocalDate): TrainingState = withTimeout(10_000) {
        var state = receive()
        while (state.plan.today != day) state = receive()
        state
    }

    @Test
    fun `saved calendar drives home and plan and a ride populates progress`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(200, 75.0), monday)
        val calendar = TrainingCalendar(
            mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.SUNDAY to 120),
            monday,
            20,
            RideEventGoal(monday.plusWeeks(3), EventFocus.CLIMB, "Hill", 45, 600),
        )
        database.trainingPlan().saveCalendar(calendar.toEntity())
        val state = firstState(monday)
        assertEquals(calendar, state.plan.calendar)
        assertEquals(20.minutes, state.today.advice.workout?.duration)
        ride(monday)
        val insights = requireNotNull(database.observeProgress(flowOf(monday)).first().insights)
        assertEquals(1, insights.current.rides)
        assertEquals(13, insights.current.load)
        assertEquals(100, insights.profile.first().watts)
    }

    @Test
    fun `a new day moves the today card, the intensity and the plan together`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 200, weightKg = 75.0), monday)
        database.adaptation().saveAdaptation(Adaptation(comeback = Comeback(monday.minusDays(7), 90)))
        ride(monday.minusDays(6))
        database.checkIns().save(CheckInEntity(monday.toEpochDay(), Condition.TIRED.name))
        val day = MutableStateFlow(monday)
        val states = database.observeTraining(day, flowOf(null)).produceIn(this)

        val before = states.of(monday)
        assertEquals(Condition.TIRED, before.today.condition)
        assertEquals(Reason.TIRED, before.today.advice.today.reason)
        assertEquals(Reason.TIRED, before.plan.todayReason)
        assertEquals(WorkoutIntensity(today = 90, chosen = 100, comeback = 90), before.intensity)
        assertEquals(90, before.today.intensityPercent)

        // Past midnight, a week after the first ride back.
        day.value = monday.plusDays(1)
        val after = states.of(monday.plusDays(1))
        assertNull(after.today.condition)
        assertEquals(after.today.advice.today.reason, after.plan.todayReason)
        assertEquals(Reason.NEXT_IN_WEEK, after.plan.todayReason)
        assertEquals(WorkoutIntensity(today = 95, chosen = 100, comeback = 95), after.intensity)
        assertEquals(95, after.today.intensityPercent)
        states.cancel()
    }

    private suspend fun firstState(day: LocalDate): TrainingState = coroutineScope {
        val states = database.observeTraining(flowOf(day), flowOf(null)).produceIn(this)
        states.of(day).also { states.cancel() }
    }

    @Test
    fun `a workout ticks its slot only if most of its hard work was ridden`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 200, weightKg = 75.0), monday)
        val hard = firstState(monday).today.advice.week.first { it.kind.isHard }.workout.name
        fun outcome(ridden: Duration) = WorkoutOutcome(100, 16.minutes, ridden)

        ride(monday, hard, outcome = outcome(4.minutes))
        val skipped = firstState(monday).today.advice.week
        assertEquals(false, skipped.first { it.workout.name == hard }.isDone)

        ride(monday.plusDays(1), hard, outcome = outcome(12.minutes))
        val done = firstState(monday.plusDays(1)).today.advice.week
        assertEquals(true, done.first { it.workout.name == hard }.isDone)
    }

    @Test
    fun `a ride counts by its riding time, not the time it was open`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 200, weightKg = 75.0), monday)

        ride(monday.minusDays(1))
        ride(monday, ridingSeconds = 300)

        val state = firstState(monday)
        assertEquals(Reason.NEXT_IN_WEEK, state.today.advice.today.reason)
        assertEquals(299L, state.today.timeRidden.inWholeSeconds)
        assertEquals(false, state.today.advice.week.any { it.isDone })
    }

    @Test
    fun `an FTP test starts as it is, and a higher FTP names the intensity it ends`() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 200, weightKg = 75.0), monday)
        database.adaptation().saveAdaptation(Adaptation(intensityPercent = 105))
        val states = database.observeTraining(flowOf(monday), flowOf(null)).produceIn(this)

        val state = states.of(monday)

        assertEquals(105, state.intensity.startingPercent(null))
        assertEquals(100, state.intensity.startingPercent(FtpTest.RAMP))
        assertEquals(105, state.intensityEndedByFtp(210))
        assertNull(state.intensityEndedByFtp(200))
        states.cancel()
    }
}
