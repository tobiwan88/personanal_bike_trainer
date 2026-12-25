package io.github.tobiwan88.biketrainer.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import io.github.tobiwan88.biketrainer.domain.RideClock
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.domain.StepTarget.FtpPercent
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideActions
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideScreen
import io.github.tobiwan88.biketrainer.route.RouteRideState
import io.github.tobiwan88.biketrainer.ui.ride.RideActions
import io.github.tobiwan88.biketrainer.ui.ride.RouteRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutActions
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import io.github.tobiwan88.biketrainer.workout.FreeRideState
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutPlayback
import io.github.tobiwan88.biketrainer.workout.WorkoutRideState
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class RideControlsTest {
    @get:Rule
    val compose = createComposeRule()

    private val used = mutableListOf<String>()

    @Test
    fun `a locked workout ignores taps until the unlock button is held`() {
        showWorkout()
        tap("Lock")

        listOf("Pause", "Hold to skip", "ERG off", "+5 %", "Lock").forEach(::tap)
        tap("Hold to unlock")
        assertEquals(emptyList(), used)

        hold("Hold to unlock")
        listOf("Pause", "ERG off", "+5 %").forEach(::tap)

        assertEquals(listOf("pause", "erg false", "intensity 5"), used)
    }

    @Test
    fun `the lock also covers the choices above the controls`() {
        compose.setContent {
            BikeTrainerTheme {
                FreeRideScreen(
                    FreeRideState(ftpWatts = 250, targetWatts = 130, clock = riding),
                    TrainerLink.READY,
                    TrainerTelemetry(),
                    RideActions({}, {}, {}),
                    FreeRideActions({ used += "mode" }, { used += "adjust" }),
                )
            }
        }
        tap("Lock")

        tap("Fixed watts")
        tap("+1 %")

        assertEquals(emptyList(), used)
    }

    @Test
    fun `the difficulty of a route can be changed, but not while locked`() {
        compose.setContent {
            BikeTrainerTheme {
                val route = Route("Hill", listOf(RoutePoint(47.0, 8.0, 0.0, 400.0), RoutePoint(47.1, 8.0, 100.0, 410.0)))
                RouteRideScreen(
                    RouteRideState(route, riding),
                    TrainerLink.READY,
                    TrainerTelemetry(),
                    RideActions({}, {}, {}),
                    adjustDifficulty = { used += "difficulty $it" },
                )
            }
        }

        tap("−10 %")
        tap("+10 %")
        tap("Lock")
        tap("+10 %")

        assertEquals(listOf("difficulty -1", "difficulty 1"), used)
    }

    private fun showWorkout() = compose.setContent {
        val workout = Workout("steady", listOf(WorkoutStep(10.minutes, FtpPercent(90.0))))
        BikeTrainerTheme {
            WorkoutRideScreen(
                WorkoutRideState(WorkoutPlayback(workout, clock = riding), ftpWatts = 250, LoadState.PowerHold(225)),
                TrainerLink.READY,
                TrainerTelemetry(),
                RideActions({ used += "pause" }, {}, {}),
                WorkoutActions({ used += "skip" }, { used += "intensity $it" }, { used += "erg $it" }),
            )
        }
    }

    private fun tap(label: String) {
        compose.onNodeWithText(label).performTouchInput { click() }
        compose.waitForIdle()
    }

    /** A finger on a button is never quite still. */
    private fun hold(label: String) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(label).performTouchInput { down(center) }
        repeat(15) {
            compose.onRoot().performTouchInput { moveBy(Offset(1f, 0f)) }
            compose.mainClock.advanceTimeBy(100)
        }
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private val riding = RideClock(2.minutes, standstill = Duration.ZERO)
}
