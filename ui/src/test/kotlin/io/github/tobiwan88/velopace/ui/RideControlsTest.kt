package io.github.tobiwan88.velopace.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import io.github.tobiwan88.velopace.domain.StepTarget.FtpPercent
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.route.RouteRideState
import io.github.tobiwan88.velopace.ui.chart.MapBackdrop
import io.github.tobiwan88.velopace.ui.ride.FreeRideActions
import io.github.tobiwan88.velopace.ui.ride.FreeRideScreen
import io.github.tobiwan88.velopace.ui.ride.RideActions
import io.github.tobiwan88.velopace.ui.ride.RouteRideScreen
import io.github.tobiwan88.velopace.ui.ride.WorkoutActions
import io.github.tobiwan88.velopace.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.velopace.ui.theme.VeloPaceTheme
import io.github.tobiwan88.velopace.workout.FreeRideState
import io.github.tobiwan88.velopace.workout.LoadState
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import io.github.tobiwan88.velopace.workout.WorkoutRideState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class RideControlsTest {
    /** As with animations switched off in the system settings, which must not shorten a hold. */
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val used = mutableListOf<String>()

    @Test
    fun `a locked workout ignores taps until the unlock button is held`() {
        showWorkout()
        tap("Lock")

        listOf("Pause", "ERG on", "+5 %", "Lock", "Hold to pause").forEach(::tap)
        compose.onNodeWithContentDescription("Hold to skip").assertExists().performTouchInput { click() }
        tap("Hold to unlock")
        assertEquals(emptyList(), used)

        hold("Hold to unlock")
        listOf("Pause", "ERG on", "+5 %").forEach(::tap)

        assertEquals(listOf("pause", "erg false", "intensity 5"), used)
    }

    @Test
    fun `holding pauses a locked ride and unlocks it`() {
        showWorkout()
        tap("Lock")

        hold("Hold to pause")

        assertEquals(listOf("pause"), used)
        compose.onNodeWithText("Hold to unlock").assertDoesNotExist()
    }

    @Test
    fun `a paused ride that is locked only offers to unlock`() {
        showWorkout(riding.copy(isPaused = true))
        tap("Lock")

        compose.onNodeWithText("Hold to pause").assertDoesNotExist()
        compose.onNodeWithText("Hold to unlock").assertExists()
    }

    @Test
    fun `a ride is finished by holding, never by a tap`() {
        showWorkout(riding.copy(isPaused = true))
        compose.onNodeWithText("Finishing saves the ride.").assertExists()

        tap("Hold to finish")
        assertEquals(emptyList(), used)
        hold("Hold to finish")

        assertEquals(listOf("finish"), used)
    }

    @Test
    fun `an accessibility service finishes a ride with its click`() {
        showWorkout(riding.copy(isPaused = true))

        compose.onNodeWithText("Hold to finish").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf("finish"), used)
    }

    @Test
    fun `a ride nobody has pedalled is not said to be saved`() {
        showWorkout(RideClock(Duration.ZERO, isPaused = true))

        compose.onNodeWithText("Finishing saves the ride.").assertDoesNotExist()
    }

    @Test
    fun `the ERG switch turns off at once, but not on again with a double tap`() {
        var isErgOn by mutableStateOf(true)
        compose.setContent {
            VeloPaceTheme {
                WorkoutRideScreen(
                    WorkoutRideState(WorkoutPlayback(steady, clock = riding), ftpWatts = 250, LoadState.PowerHold(225), isErgOn),
                    TrainerLink.READY,
                    TrainerTelemetry(),
                    RideActions({}, {}, {}),
                    WorkoutActions({}, {}, { isErgOn = it }),
                )
            }
        }
        compose.onNodeWithText("ERG on").assertIsOn()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("ERG on").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("ERG off").assertIsOff().performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("ERG off").assertIsOff()

        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("ERG off").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("ERG on").assertIsOn()
    }

    @Test
    fun `the lock also covers the choices above the controls`() {
        compose.setContent {
            VeloPaceTheme {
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
            VeloPaceTheme {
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

    @Test
    fun `the tilted view stays chosen when the phone is turned, and the lock covers it`() {
        var isWide by mutableStateOf(false)
        compose.setContent {
            VeloPaceTheme {
                val route = Route("Hill", listOf(RoutePoint(47.0, 8.0, 0.0, 400.0), RoutePoint(47.01, 8.0, 1_100.0, 410.0)))
                Box(if (isWide) Modifier.size(640.dp, 360.dp) else Modifier.size(360.dp, 640.dp)) {
                    RouteRideScreen(
                        RouteRideState(route, riding),
                        TrainerLink.READY,
                        TrainerTelemetry(),
                        RideActions({}, {}, {}),
                        adjustDifficulty = {},
                        map = MapBackdrop(isTopo = true) { _, _ -> },
                    )
                }
            }
        }

        tap("Tilted")
        isWide = true
        compose.waitForIdle()
        compose.onNodeWithText("2D").assertExists()

        tap("Lock")
        tap("2D")
        compose.onNodeWithText("2D").assertExists()
    }

    private fun showWorkout(clock: RideClock = riding) = compose.setContent {
        VeloPaceTheme {
            WorkoutRideScreen(
                WorkoutRideState(WorkoutPlayback(steady, clock = clock), ftpWatts = 250, LoadState.PowerHold(225)),
                TrainerLink.READY,
                TrainerTelemetry(),
                RideActions({ used += "pause" }, {}, { used += "finish" }),
                WorkoutActions({ used += "skip" }, { used += "intensity $it" }, { used += "erg $it" }),
            )
        }
    }

    private val steady = Workout("steady", listOf(WorkoutStep(10.minutes, FtpPercent(90.0))))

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
