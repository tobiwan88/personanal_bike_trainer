package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.IntervalReview
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.record
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutComparisonTest {
    private val database = (RuntimeEnvironment.getApplication() as VeloPaceApplication).database
    private val sessions = database.sessions()

    @AfterTest
    fun close() = database.close()

    private suspend fun ride(start: Long, simulated: Boolean = false, target: Double = 90.0, title: String = "Tempo", ftp: Int = 200): Long {
        val id = sessions.insert(
            SessionEntity(
                title = title,
                startedAtMs = start,
                endedAtMs = start + 5,
                ftpWatts = ftp,
                weightKg = 70.0,
                effort = 6,
                simulated = simulated,
            ),
        )
        sessions.record(id, RideEvent(RideEventType.STEP_STARTED, start, step = 1, targetStartPercent = target))
        sessions.record(id, RideSample(start, powerWatts = 170, cadenceRpm = 90.0, heartRateBpm = 140))
        sessions.record(id, RideSample(start + 1, powerWatts = 190, cadenceRpm = 94.0))
        sessions.record(id, RideEvent(RideEventType.STEP_STARTED, start + 2, step = 2))
        sessions.record(id, RideEvent(RideEventType.STEP_SKIPPED, start + 3, step = 2))
        return id
    }

    @Test
    fun `only earlier real rides with matching step targets qualify regardless of FTP`() = runBlocking {
        val first = ride(10)
        val second = ride(20)
        val simulator = ride(30, simulated = true)
        ride(40, target = 80.0)
        ride(50, title = "Other")
        val current = ride(60, ftp = 220)
        ride(70)
        val options = requireNotNull(sessions.loadSession(current)).previousWorkouts
        assertEquals(listOf(PreviousWorkout(second, 20, 200, 6), PreviousWorkout(first, 10, 200, 6)), options)
        assertEquals(emptyList(), requireNotNull(sessions.loadSession(simulator)).previousWorkouts)
        assertEquals(
            listOf(IntervalReview(1, null, 180, false, 140, 92), IntervalReview(2, null, null, true)),
            sessions.loadComparison(options.last()).intervals,
        )
    }
}
