package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.StepTarget.FreeRide
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.route.RouteRideState
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.MapBackdrop
import io.github.tobiwan88.velopace.ui.ride.FreeRideActions
import io.github.tobiwan88.velopace.ui.ride.FreeRideScreen
import io.github.tobiwan88.velopace.ui.ride.RideActions
import io.github.tobiwan88.velopace.ui.ride.RouteRideScreen
import io.github.tobiwan88.velopace.ui.ride.WorkoutActions
import io.github.tobiwan88.velopace.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.velopace.ui.theme.NumberStyle
import io.github.tobiwan88.velopace.workout.ComfortNotice
import io.github.tobiwan88.velopace.workout.FreeRideMode
import io.github.tobiwan88.velopace.workout.FreeRideState
import io.github.tobiwan88.velopace.workout.LoadState
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import io.github.tobiwan88.velopace.workout.WorkoutRideState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.robolectric.annotation.Config

abstract class TallRideScreens : ScreenshotTest() {
    protected val riding = TrainerTelemetry(powerWatts = 273, cadenceRpm = 92.0, heartRateBpm = 167)

    private val rideActions = RideActions({}, {}, {})

    /** No label may be cut off and no control squeezed, whatever the language and font size. */
    override fun inspect() {
        // The map's own view switch is a small overlay, not a control of the ride.
        val mapViews = listOf(text(R.string.view_tilted), "2D")
        val roles = SemanticsMatcher("is a control") {
            it.config.getOrNull(SemanticsProperties.Role) in listOf(Role.Button, Role.Switch) &&
                it.config.getOrNull(SemanticsProperties.Text)?.none { text -> text.text in mapViews } != false
        }
        val smallest = with(compose.density) { 64.dp.roundToPx() }
        val squeezed = compose.onAllNodes(roles).fetchSemanticsNodes().filter { it.size.height < smallest }
        assertEquals(emptyList(), squeezed.map { "${it.config} ${it.size}" }, "controls under 64 dp")

        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        val layouts = texts.fetchSemanticsNodes().mapNotNull { node ->
            val results = mutableListOf<TextLayoutResult>()
            val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.firstOrNull()
        }
        assertEquals(emptyList<String>(), layouts.filter { it.isCut() }.map { it.layoutInput.text.text }, "cut off labels")

        val tiny = layouts.map { it.layoutInput }.filter {
            it.style.fontFeatureSettings == NumberStyle.fontFeatureSettings &&
                with(it.density) { it.style.fontSize.toDp() } < SmallestReadableDigits
        }
        assertEquals(emptyList<String>(), tiny.map { it.text.text }, "digits too small to read from the saddle")
    }

    /** Not by didOverflowWidth: it compares with the width offered, not with the width taken. */
    private fun TextLayoutResult.isCut() = didOverflowHeight ||
        getLineEnd(lineCount - 1) < layoutInput.text.length ||
        (0 until lineCount).any { isLineEllipsized(it) || getLineRight(it) - getLineLeft(it) > size.width + 1 }

    @Test fun workoutRideThenLock() {
        capture("ride-workout") { WorkoutRide(LoadState.PowerHold(275)) }
        tap(R.string.lock)
        snapshot("ride-locked")
    }

    @Test fun spinUp() = capture("ride-spin-up") {
        WorkoutRide(LoadState.CadenceProtection(), telemetry = riding.copy(powerWatts = 96, cadenceRpm = 38.0))
    }

    @Test fun paused() = capture("ride-paused") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true), telemetry = riding.copy(powerWatts = 0, cadenceRpm = 0.0))
    }

    @Test fun trainerLost() = capture("ride-trainer-lost") {
        WorkoutRide(LoadState.LinkLost, RideClock(18.minutes, standstill = Duration.ZERO, linkOutage = 8.seconds), link = TrainerLink.LOST, telemetry = TrainerTelemetry(heartRateBpm = 161))
    }

    @Test fun ergOff() = capture("ride-erg-off") { WorkoutRide(LoadState.Direct(TrainerLoad.Free), isErgOn = false) }

    @Test fun countdown() = capture("ride-countdown") { WorkoutRide(LoadState.PowerHold(275), position = 21.minutes - 3.seconds) }

    @Test fun countdownNotice() = capture("ride-next-step") { WorkoutRide(LoadState.PowerHold(275), position = 21.minutes - 9.seconds) }

    @Test
    @Config(qualifiers = NARROW_PHONE)
    fun workoutRideNarrowPhone() = capture("ride-workout-narrow") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = NARROW_PHONE)
    fun pausedNarrowPhone() = capture("ride-paused-narrow") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test fun routeRideThenLock() {
        capture("ride-route") { RouteRide() }
        tap(R.string.lock)
        snapshot("ride-route-locked")
    }

    @Test fun routeRideMap() = capture("ride-route-map") { RouteRide(map = fakeMap) }

    @Test fun routeRideTopoThenTilt() {
        capture("ride-route-topo") { RouteRide(map = fakeBackdrop(isTopo = true)) }
        tap(R.string.view_tilted)
        snapshot("ride-route-tilted")
    }

    @Test fun freeRideGrade() = capture("ride-free-grade") { FreeRide(free.copy(chosenGradePercent = 5)) }

    @Test fun freeRideWatts() = capture("ride-free-watts") { FreeRide(free.copy(mode = FreeRideMode.POWER)) }

    @Test fun drinkReminder() = capture("ride-drink") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.DRINK)
    }

    @Test fun fanReminder() = capture("ride-free-fan") { FreeRide(free, comfort = ComfortNotice.FAN) }

    @Test fun highHeartRate() = capture("ride-heart-rate") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Test fun freeRideStart() = capture("ride-free-start") {
        FreeRide(
            FreeRideState(ftpWatts = 250, targetWatts = 130),
            TrainerTelemetry(powerWatts = 0, cadenceRpm = 0.0, heartRateBpm = 88),
        )
    }

    @Test fun freeRideSpinUp() = capture("ride-free-spin-up") {
        FreeRide(
            free.copy(mode = FreeRideMode.POWER, loadState = LoadState.CadenceProtection()),
            riding.copy(powerWatts = 96, cadenceRpm = 38.0),
        )
    }

    @Test fun workoutRideWithoutErg() = capture("ride-workout-without-erg") {
        WorkoutRide(LoadState.Direct(TrainerLoad.Free), capabilities = noErg)
    }

    @Test fun routeRideWithoutGrade() = capture("ride-route-without-grade") { RouteRide(capabilities = noGrade) }

    @Test fun freeRideWithoutGrade() = capture("ride-free-without-grade") {
        FreeRide(free.copy(mode = FreeRideMode.POWER), capabilities = noGrade)
    }

    @Test fun workoutRideUntestedTrainer() = capture("ride-workout-untested") {
        WorkoutRide(LoadState.PowerHold(275), capabilities = TrainerCapabilities(isUntested = true))
    }

    @Test fun workoutRideDisplayOnly() = capture("ride-workout-display-only") {
        WorkoutRide(LoadState.Direct(TrainerLoad.Free), capabilities = displayOnly)
    }

    @Test fun freeRideDisplayOnly() = capture("ride-free-display-only") { FreeRide(free, capabilities = displayOnly) }

    @Composable
    protected fun WorkoutRide(
        loadState: LoadState,
        clock: RideClock = RideClock(18.minutes, standstill = Duration.ZERO),
        link: TrainerLink = TrainerLink.READY,
        telemetry: TrainerTelemetry = riding,
        isErgOn: Boolean = true,
        position: Duration = 18.minutes + 18.seconds,
        comfort: ComfortNotice? = null,
        capabilities: TrainerCapabilities = TrainerCapabilities(),
    ) = WorkoutRideScreen(
        WorkoutRideState(WorkoutPlayback(intervals, position, clock = clock), ftpWatts = 250, loadState, isErgOn),
        link,
        telemetry,
        rideActions,
        WorkoutActions({}, {}, {}),
        comfort,
        capabilities,
    )

    protected val free = FreeRideState(
        ftpWatts = 250,
        targetWatts = 260,
        clock = RideClock(24.minutes, standstill = Duration.ZERO),
        distanceMeters = 11_300.0,
        metersPerSecond = 6.4,
    )

    @Composable
    protected fun FreeRide(
        state: FreeRideState,
        telemetry: TrainerTelemetry = riding,
        comfort: ComfortNotice? = null,
        capabilities: TrainerCapabilities = TrainerCapabilities(),
    ) = FreeRideScreen(state, TrainerLink.READY, telemetry, rideActions, FreeRideActions({}, {}), comfort, capabilities)

    @Composable
    protected fun RouteRide(
        map: MapBackdrop? = null,
        isPaused: Boolean = false,
        capabilities: TrainerCapabilities = TrainerCapabilities(),
    ) = RouteRideScreen(
        RouteRideState(
            route,
            RideClock(24.minutes, standstill = Duration.ZERO, isPaused = isPaused),
            distanceMeters = 5_800.0,
            gradePercent = 7.8,
            metersPerSecond = 3.9,
        ),
        TrainerLink.READY,
        riding,
        rideActions,
        {},
        map,
        capabilities = capabilities,
    )

    protected val noErg = TrainerCapabilities(targetPower = false)
    private val noGrade = TrainerCapabilities(roadGrade = false)
    protected val displayOnly = TrainerCapabilities(targetPower = false, roadGrade = false)
}

// These screens cap text at 130%, so 200% exercises the same layout.
abstract class MediumRideScreens : TallRideScreens() {
    @Test
    @Config(qualifiers = LANDSCAPE)
    fun workoutRideLandscapeThenLock() {
        capture("ride-workout-landscape") { WorkoutRide(LoadState.PowerHold(275)) }
        tap(R.string.lock)
        snapshot("ride-locked-landscape")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun pausedLandscape() = capture("ride-paused-landscape") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun routeRideLandscape() = capture("ride-route-landscape") { RouteRide() }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun routeRideMapLandscape() = capture("ride-route-map-landscape") { RouteRide(map = fakeMap) }

    @Config(qualifiers = MEDIUM_PHONE)
    @Test
    fun highHeartRateMedium() = capture("ride-heart-rate-medium") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun freeRideLandscape() = capture("ride-free-landscape") { FreeRide(free.copy(chosenGradePercent = 5)) }

    @Test
    @Config(qualifiers = TABLET_PORTRAIT)
    fun workoutRideTabletPortrait() = capture("ride-workout-tablet-portrait") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = TABLET_LANDSCAPE)
    fun workoutRideTabletLandscape() = capture("ride-workout-tablet-landscape") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = TABLET_LANDSCAPE)
    fun routeRideTabletLandscape() = capture("ride-route-tablet-landscape") { RouteRide(map = fakeMap) }
}

// Compact screens cap text at 100%. Exercise that limit with the largest requested size.
abstract class CompactRideScreens : MediumRideScreens() {
    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun workoutRideSmallPhone() = capture("ride-workout-small") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun pausedSmallPhone() = capture("ride-paused-small") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun workoutRideSmallLandscape() = capture("ride-workout-small-landscape") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun freeRideSmallLandscape() = capture("ride-free-small-landscape") { FreeRide(free) }

    @Test
    @Config(qualifiers = LOW_LANDSCAPE)
    fun routeRideLowLandscape() = capture("ride-route-map-low-landscape") { RouteRide(map = fakeMap) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun routeRideSmallPhone() = capture("ride-route-small") { RouteRide(map = fakeMap, isPaused = true) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun routeRideSmallLandscape() = capture("ride-route-small-landscape") { RouteRide(map = fakeMap) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun routeRidePausedSmallLandscape() {
        capture("ride-route-paused-small-landscape") { RouteRide(map = fakeMap, isPaused = true) }

        val profile = compose.onNodeWithContentDescription(route.name).fetchSemanticsNode()
        assertTrue(profile.size.height >= with(compose.density) { 20.dp.roundToPx() }, "elevation profile ${profile.size}")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun routeRideTiltedSmallPhone() = capture("ride-route-tilted-small", tap = text(R.string.view_tilted)) {
        RouteRide(map = fakeBackdrop(isTopo = true), isPaused = true)
    }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun routeRideTiltedSmallLandscape() = capture("ride-route-tilted-small-landscape", tap = text(R.string.view_tilted)) {
        RouteRide(map = fakeBackdrop(isTopo = true))
    }

    @Config(qualifiers = SMALL_PHONE)
    @Test
    fun highHeartRateSmall() = capture("ride-heart-rate-small") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Config(qualifiers = SMALL_LANDSCAPE)
    @Test
    fun highHeartRateSmallLandscape() = capture("ride-heart-rate-small-landscape") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun freeRideSmallPhone() = capture("ride-free-small") {
        FreeRide(free.copy(mode = FreeRideMode.POWER, clock = RideClock(84.minutes, standstill = Duration.ZERO, isPaused = true)))
    }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun workoutRideWithoutErgSmallLandscape() = capture("ride-workout-without-erg-small-landscape") {
        WorkoutRide(LoadState.Direct(TrainerLoad.Free), capabilities = noErg)
    }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun routeRideUntestedWithoutGradeSmallLandscape() = capture("ride-route-untested-small-landscape") {
        RouteRide(map = fakeMap, capabilities = TrainerCapabilities(roadGrade = false, isUntested = true))
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun routeRideDisplayOnlySmallPhone() = capture("ride-route-display-only-small") {
        RouteRide(map = fakeMap, capabilities = displayOnly)
    }
}

private val SmallestReadableDigits = 32.dp

open class RideScreenshotTest : MediumRideScreens()

/** The same screens in German, where words are longer. */
class GermanRideScreenshotTest : RideScreenshotTest() {
    override val language = GERMAN
}

class LargeTextRideScreenshotTest : TallRideScreens() {
    override val fontScale = 1.3f
}

class HugeTextRideScreenshotTest : CompactRideScreens() {
    override val fontScale = 2f
}

class GermanLargeTextRideScreenshotTest : TallRideScreens() {
    override val language = GERMAN
    override val fontScale = 1.3f
}

class GermanHugeTextRideScreenshotTest : CompactRideScreens() {
    override val language = GERMAN
    override val fontScale = 2f
}
