package io.github.tobiwan88.velopace.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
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
import io.github.tobiwan88.velopace.workout.EaseReason
import io.github.tobiwan88.velopace.workout.FreeRideState
import io.github.tobiwan88.velopace.workout.LiveCoach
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

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class RideControlsTest {
    /** As with animations switched off in the system settings, which must not shorten a hold. */
    @get:Rule
    val compose = createComposeRule(
        effectContext = object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    private val used = mutableListOf<String>()

    @Test
    fun `a locked workout ignores taps until the unlock button is held`() {
        showWorkout()
        val covered = listOf("Pause", "ERG on", "+5 %", "Lock").map(::centerOf) +
            compose.onNodeWithContentDescription("Hold to skip").fetchSemanticsNode().boundsInRoot.center
        tap("Lock")

        covered.forEach(::tapAt)
        listOf("Hold to pause", "Hold to unlock").forEach(::tap)
        assertEquals(emptyList(), used)

        hold("Hold to unlock")
        listOf("Pause", "ERG on", "+5 %").forEach(::tap)

        assertEquals(listOf("pause", "erg false", "intensity 5"), used)
    }

    @Test
    fun `an accessibility service finds only the hold buttons on a locked screen`() {
        showWorkout()
        tap("Lock")

        listOf("Pause", "ERG on", "+5 %", "Lock").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithContentDescription("Hold to skip").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
    }

    @Test
    fun `a keyboard cannot reach what the lock covers`() {
        lateinit var focus: FocusManager
        lateinit var inputMode: InputModeManager
        compose.setContent {
            focus = LocalFocusManager.current
            inputMode = LocalInputModeManager.current
            Workout(riding)
        }
        tap("Lock")

        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        repeat(12) {
            compose.runOnIdle { focus.moveFocus(FocusDirection.Next) }
            compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        }

        assertEquals(emptyList(), used)
    }

    @Test
    fun `holding Enter finishes, pressing it does not`() {
        showWorkout(riding.copy(isPaused = true))

        compose.onNodeWithText("Hold to finish").requestFocus().performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        assertEquals(emptyList(), used)

        holdKey("Hold to finish", Key.Enter)
        assertEquals(listOf("finish"), used)
    }

    @Test
    fun `a D-pad pauses a locked ride and unlocks it`() {
        showWorkout()
        tap("Lock")

        holdKey("Hold to pause", Key.DirectionCenter)

        assertEquals(listOf("pause"), used)
        compose.onNodeWithText("Hold to unlock").assertDoesNotExist()
    }

    @Test
    fun `a keyboard unlocks a locked ride`() {
        showWorkout()
        tap("Lock")

        holdKey("Hold to unlock", Key.NumPadEnter)

        compose.onNodeWithText("Hold to unlock").assertDoesNotExist()
    }

    @Test
    fun `a double tap on Pause while standing still does not resume`() {
        var clock by mutableStateOf(riding.copy(standstill = RideClock.STANDSTILL_GRACE))
        compose.setContent { Workout(clock, pause = { clock = clock.copy(isPaused = true) }) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("Pause").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Resume").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf("pause"), used)

        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Resume").performTouchInput { click() }
        assertEquals(listOf("pause", "resume"), used)
    }

    @Test
    fun `a turn of the crank does not take Finish away from the finger holding it`() {
        var clock by mutableStateOf(riding.copy(standstill = RideClock.STANDSTILL_GRACE))
        compose.setContent { Workout(clock) }
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("Hold to finish").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)
        clock = riding
        compose.mainClock.advanceTimeBy(1_200)
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)

        assertEquals(listOf("finish"), used)
        compose.onNodeWithText("Hold to finish").assertDoesNotExist()
        compose.onNodeWithContentDescription("Hold to skip").assertExists()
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
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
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
        val covered = listOf("Fixed watts", "+1 %").map(::centerOf)
        tap("Lock")

        compose.onNodeWithText("Fixed watts").assertDoesNotExist()
        covered.forEach(::tapAt)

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
        val more = centerOf("+10 %")
        tap("+10 %")
        tap("Lock")
        tapAt(more)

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

        val viewSwitch = centerOf("2D")
        tap("Lock")

        // Neither the view switch nor the links to the map's sources.
        compose.onNodeWithText("2D").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        tapAt(viewSwitch)
        hold("Hold to unlock")
        compose.onNodeWithText("2D").assertExists()
    }

    @Test
    fun `live adjustment waits for a decision and respects the screen lock`() {
        compose.setContent { Workout(riding, coach = LiveCoach(EaseReason.POWER)) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList(), used)
        tap("Lock")
        compose.onNodeWithText("To 95 %").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        hold("Hold to unlock")
        tap("To 95 %")
        assertEquals(listOf("coach true"), used)
    }

    private fun showWorkout(clock: RideClock = riding) = compose.setContent { Workout(clock) }

    @Composable
    private fun Workout(clock: RideClock, pause: () -> Unit = {}, coach: LiveCoach = LiveCoach()) = VeloPaceTheme {
        WorkoutRideScreen(
            WorkoutRideState(WorkoutPlayback(steady, clock = clock), ftpWatts = 250, LoadState.PowerHold(225), coach = coach),
            TrainerLink.READY,
            TrainerTelemetry(),
            RideActions(
                {
                    used += "pause"
                    pause()
                },
                { used += "resume" },
                { used += "finish" },
            ),
            WorkoutActions({ used += "skip" }, { used += "intensity $it" }, { used += "erg $it" }, { used += "coach $it" }),
        )
    }

    private val steady = Workout("steady", listOf(WorkoutStep(10.minutes, FtpPercent(90.0))))

    private fun tap(label: String) {
        compose.onNodeWithText(label).performTouchInput { click() }
        compose.waitForIdle()
    }

    private fun centerOf(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.center

    private fun tapAt(position: Offset) {
        compose.onRoot().performTouchInput { click(position) }
        compose.waitForIdle()
    }

    private fun holdKey(label: String, key: Key) {
        compose.onNodeWithText(label).requestFocus()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performKeyInput { keyDown(key) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().performKeyInput { keyUp(key) }
        compose.mainClock.autoAdvance = true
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
