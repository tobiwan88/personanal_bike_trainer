package io.github.tobiwan88.biketrainer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tobiwan88.biketrainer.domain.Activity
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Comeback
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.domain.RestingHeartRate
import io.github.tobiwan88.biketrainer.domain.TimeSpan
import io.github.tobiwan88.biketrainer.domain.RideStats
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RideClock
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RideRecord
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.domain.StepTarget.FreeRide
import io.github.tobiwan88.biketrainer.domain.StepTarget.FtpPercent
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.TrainingWeek
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutOutcome
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.route.RouteRideState
import io.github.tobiwan88.biketrainer.ui.chart.MapBackdrop
import io.github.tobiwan88.biketrainer.ui.detail.FolderChoice
import io.github.tobiwan88.biketrainer.ui.detail.PlanActions
import io.github.tobiwan88.biketrainer.ui.detail.RoutePlanScreen
import io.github.tobiwan88.biketrainer.ui.detail.SessionActions
import io.github.tobiwan88.biketrainer.ui.detail.SessionScreen
import io.github.tobiwan88.biketrainer.ui.detail.WorkoutPlanScreen
import io.github.tobiwan88.biketrainer.ui.editor.EditorActions
import io.github.tobiwan88.biketrainer.ui.editor.WorkoutEditorScreen
import io.github.tobiwan88.biketrainer.ui.home.AboutScreen
import io.github.tobiwan88.biketrainer.ui.home.DevicePickerActions
import io.github.tobiwan88.biketrainer.ui.home.DevicePickerScreen
import io.github.tobiwan88.biketrainer.ui.home.DeviceSearch
import io.github.tobiwan88.biketrainer.ui.home.HealthAvailability
import io.github.tobiwan88.biketrainer.ui.home.HealthSetting
import io.github.tobiwan88.biketrainer.ui.home.HomeActions
import io.github.tobiwan88.biketrainer.ui.home.HomeContent
import io.github.tobiwan88.biketrainer.ui.home.HomeScreen
import io.github.tobiwan88.biketrainer.ui.home.IntensitySetting
import io.github.tobiwan88.biketrainer.ui.home.NearbyDevice
import io.github.tobiwan88.biketrainer.ui.home.OnboardingActions
import io.github.tobiwan88.biketrainer.ui.home.OnboardingScreen
import io.github.tobiwan88.biketrainer.ui.home.RouteEntry
import io.github.tobiwan88.biketrainer.ui.home.SessionEntry
import io.github.tobiwan88.biketrainer.ui.home.SettingsActions
import io.github.tobiwan88.biketrainer.ui.home.SettingsScreen
import io.github.tobiwan88.biketrainer.ui.home.Today
import io.github.tobiwan88.biketrainer.ui.home.WorkoutEntry
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListActions
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanContent
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreenActions
import io.github.tobiwan88.biketrainer.ui.progress.ProgressContent
import io.github.tobiwan88.biketrainer.ui.progress.ProgressScreen
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideActions
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.RideActions
import io.github.tobiwan88.biketrainer.ui.ride.RouteRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutActions
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import io.github.tobiwan88.biketrainer.workout.ComfortNotice
import io.github.tobiwan88.biketrainer.workout.FreeRideMode
import io.github.tobiwan88.biketrainer.workout.FreeRideState
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutPlayback
import io.github.tobiwan88.biketrainer.workout.WorkoutRideState
import io.github.tobiwan88.biketrainer.workout.plan.AdaptationInput
import io.github.tobiwan88.biketrainer.workout.plan.AdaptationRules
import io.github.tobiwan88.biketrainer.workout.plan.TrainingAdvisor
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind
import io.github.tobiwan88.biketrainer.workout.toBlocks
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.junit.rules.ExternalResource
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.LocalDate
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Renders every screen with realistic data into build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PORTRAIT)
open class ScreenshotTest {
    /** Added to each test's screen, and the folder its pictures go to. */
    protected open val language: String? = null

    /** Before the screen is created, or it would start in English. */
    @get:Rule(order = 0)
    val inLanguage = object : ExternalResource() {
        override fun before() {
            language?.let { RuntimeEnvironment.setQualifiers("+$it") }
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun text(id: Int, vararg arguments: Any) =
        RuntimeEnvironment.getApplication().getString(id, *arguments)

    private val intervals = Workout(
        "4 × 4 min VO₂max",
        listOf(WorkoutStep(10.minutes, FtpPercent(45.0, 75.0))) +
            List(4) { listOf(WorkoutStep(4.minutes, FtpPercent(110.0)), WorkoutStep(3.minutes, FtpPercent(50.0))) }.flatten() +
            WorkoutStep(8.minutes, FtpPercent(65.0, 40.0)),
    )
    private val sweetSpot = Workout(
        "Sweet spot 2 × 20",
        listOf(
            WorkoutStep(8.minutes, FtpPercent(50.0, 75.0)),
            WorkoutStep(20.minutes, FtpPercent(90.0)),
            WorkoutStep(5.minutes, FtpPercent(55.0)),
            WorkoutStep(20.minutes, FtpPercent(90.0)),
            WorkoutStep(7.minutes, FreeRide),
        ),
    )
    private val route = Route(
        "Albula from Filisur",
        (0..160).map {
            val latitude = 46.6 + 0.0004 * it + 0.006 * sin(it / 11.0)
            val longitude = 9.6 + 0.0009 * it + 0.008 * sin(it / 6.0)
            RoutePoint(latitude, longitude, it * 100.0, 1000 + it * 7.5 + 60 * sin(it / 9.0))
        },
    )
    private val riding = TrainerTelemetry(powerWatts = 273, cadenceRpm = 92.0, heartRateBpm = 167)
    private val rideActions = RideActions({}, {}, {})

    @Test fun workoutRide() = capture("ride-workout") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun workoutRideLandscape() = capture("ride-workout-landscape") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun workoutRideSmallPhone() = capture("ride-workout-small") { WorkoutRide(LoadState.PowerHold(275)) }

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

    @Test fun locked() = capture("ride-locked", tap = text(R.string.lock)) { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun pausedSmallPhone() = capture("ride-paused-small") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test
    @Config(qualifiers = NARROW_PHONE)
    fun workoutRideNarrowPhone() = capture("ride-workout-narrow") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = NARROW_PHONE)
    fun pausedNarrowPhone() = capture("ride-paused-narrow") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun pausedLandscape() = capture("ride-paused-landscape") {
        WorkoutRide(LoadState.PowerHold(275), RideClock(17.minutes, standstill = Duration.ZERO, isPaused = true))
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun lockedLandscape() = capture("ride-locked-landscape", tap = text(R.string.lock)) { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun workoutRideSmallLandscape() = capture("ride-workout-small-landscape") { WorkoutRide(LoadState.PowerHold(275)) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun freeRideSmallLandscape() = capture("ride-free-small-landscape") { FreeRide(free) }

    @Test fun routeRide() = capture("ride-route") { RouteRide() }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun routeRideLandscape() = capture("ride-route-landscape") { RouteRide() }

    @Test fun routeRideMap() = capture("ride-route-map") { RouteRide(map = fakeMap) }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun routeRideMapLandscape() = capture("ride-route-map-landscape") { RouteRide(map = fakeMap) }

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
    fun routeRidePausedSmallLandscape() = capture("ride-route-paused-small-landscape") { RouteRide(map = fakeMap, isPaused = true) }

    @Test fun routeRideTopo() = capture("ride-route-topo") { RouteRide(map = fakeBackdrop(isTopo = true)) }

    @Test fun routeRideTilted() = capture("ride-route-tilted", tap = text(R.string.view_tilted)) {
        RouteRide(map = fakeBackdrop(isTopo = true))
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

    @Test fun settingsTopoMap() = capture(
        "settings-topo-map",
        scrollTo = text(R.string.topo_map),
        before = { tick(R.string.routes_and_map) },
    ) {
        Settings(RiderSettings(ftpWatts = 250, weightKg = 75.0, onlineMap = true))
    }

    @Test fun routeRideLocked() = capture("ride-route-locked", tap = text(R.string.lock)) { RouteRide() }

    @Test fun freeRideGrade() = capture("ride-free-grade") { FreeRide(free.copy(chosenGradePercent = 5)) }

    @Test fun freeRideWatts() = capture("ride-free-watts") { FreeRide(free.copy(mode = FreeRideMode.POWER)) }

    @Test fun drinkReminder() = capture("ride-drink") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.DRINK)
    }

    @Test fun fanReminder() = capture("ride-free-fan") { FreeRide(free, comfort = ComfortNotice.FAN) }

    @Test fun highHeartRate() = capture("ride-heart-rate") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Config(qualifiers = SMALL_PHONE)
    @Test fun highHeartRateSmall() = capture("ride-heart-rate-small") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Config(qualifiers = SMALL_LANDSCAPE)
    @Test fun highHeartRateSmallLandscape() = capture("ride-heart-rate-small-landscape") {
        WorkoutRide(LoadState.PowerHold(275), comfort = ComfortNotice.HIGH_HEART_RATE)
    }

    @Test fun settingsReminders() = capture("settings-reminders", before = { tick(R.string.ride_and_sounds) }) {
        Settings()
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

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun freeRideLandscape() = capture("ride-free-landscape") { FreeRide(free.copy(chosenGradePercent = 5)) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun freeRideSmallPhone() = capture("ride-free-small") {
        FreeRide(free.copy(mode = FreeRideMode.POWER, clock = RideClock(84.minutes, standstill = Duration.ZERO, isPaused = true)))
    }

    @Test fun home() = capture("home") {
        HomeScreen(
            HomeContent(
                trainerName = "DIRETO XR 0412",
                strapName = "HRM-Dual",
                workouts = listOf(WorkoutEntry(1, intervals), WorkoutEntry(2, sweetSpot)),
                routes = listOf(RouteEntry(1, route, route.distanceMeters, route.ascentMeters)),
                today = Today(
                    Condition.GOOD,
                    TrainingAdvisor.advise(
                        RiderSettings(ftpWatts = 250, weightKg = 75.0),
                        listOf(PastRide(LocalDate.of(2027, 1, 4), hardSeconds = 900)),
                        Condition.GOOD,
                        LocalDate.of(2027, 1, 7),
                    ),
                    WorkoutEntry(null, sweetSpot),
                ),
                sessions = listOf(
                    SessionEntry(2, sweetSpot.name, "23 Dec 2026", 50),
                    SessionEntry(1, route.name, "20 Dec 2026", 71),
                ),
            ),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    private val proposalToday = LocalDate.of(2027, 1, 14)
    private val proposalSettings = RiderSettings(ftpWatts = 220, weightKg = 75.0)

    private fun record(
        daysAgo: Long,
        title: String,
        vararg bests: Pair<Duration, Int>,
        ftpTest: FtpTest? = null,
        effort: Int? = null,
        isImported: Boolean = false,
        outcome: WorkoutOutcome? = null,
    ) = RideRecord(
        startedAtMs = proposalToday.minusDays(daysAgo).toEpochDay() * 86_400_000,
        day = proposalToday.minusDays(daysAgo),
        title = title,
        ridingTime = 55.minutes,
        bestWatts = bests.toMap(),
        effort = effort,
        ftpTest = ftpTest,
        isImported = isImported,
        outcome = outcome,
    )

    private fun hardWorkout(
        daysAgo: Long,
        title: String,
        ridden: Duration = 24.minutes,
        ergOff: Duration = Duration.ZERO,
        drop: Int = 0,
        effort: Int = 7,
    ) = record(daysAgo, title, effort = effort, outcome = WorkoutOutcome(100, 24.minutes, ridden, ergOff, drop))

    private val struggles = listOf(
        hardWorkout(2, "Threshold 3 × 8", ridden = 9.minutes, ergOff = 4.minutes),
        hardWorkout(6, "Sweet spot 3 × 12", drop = 10, effort = 9),
    )

    /** The home screen with what the rules make of [records]. */
    @Composable
    private fun HomeWithProposal(
        records: List<RideRecord>,
        adaptation: Adaptation = Adaptation(),
        settings: RiderSettings = proposalSettings,
        rideDays: List<LocalDate> = records.map { it.day },
    ) {
        val input = AdaptationInput(settings, adaptation, rideDays, records, emptyList(), null, proposalToday)
        val intensity = AdaptationRules.intensityPercent(settings, adaptation, rideDays, proposalToday)
        val advice = TrainingAdvisor.advise(settings, rideDays.map { PastRide(it, 0) }, null, proposalToday)
        HomeScreen(
            HomeContent(
                today = Today(
                    null,
                    advice,
                    advice.workout?.let { WorkoutEntry(null, it) },
                    proposal = assertNotNull(AdaptationRules.propose(input)),
                    intensityPercent = intensity,
                ),
            ),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    @Test fun proposalBreak() = capture("proposal-break") {
        HomeWithProposal(emptyList(), rideDays = listOf(proposalToday.minusDays(31)))
    }

    @Test fun proposalRaiseFtp() = capture("proposal-ftp-raise") {
        HomeWithProposal(listOf(record(3, "Morning ride", 20.minutes to 251, isImported = true)))
    }

    @Test fun proposalRaiseFtpCriticalPower() = capture("proposal-ftp-critical-power") {
        HomeWithProposal(
            listOf(
                record(2, "Albula from Filisur", 2.minutes to 355, 10.minutes to 255),
                record(9, "Free ride", 5.minutes to 280),
            ),
        )
    }

    @Test fun proposalLowerFtp() = capture("proposal-ftp-lower") {
        HomeWithProposal(listOf(record(1, "FTP ramp test", 1.minutes to 260, ftpTest = FtpTest.RAMP)))
    }

    @Test fun proposalEasier() = capture("proposal-easier") { HomeWithProposal(struggles) }

    @Test fun proposalStruggleFtp() = capture("proposal-ftp-struggle") {
        HomeWithProposal(struggles, Adaptation(intensityPercent = 90))
    }

    @Test fun proposalRaiseFtpAboveTargets() = capture("proposal-ftp-raise-105", scrollTo = text(R.string.use_ftp, 231)) {
        HomeWithProposal(listOf(record(3, "Morning ride", 20.minutes to 251)), Adaptation(intensityPercent = 105))
    }

    @Test fun proposalEasierComeback() = capture("proposal-easier-comeback", scrollTo = text(R.string.start_percent, 90)) {
        HomeWithProposal(struggles, Adaptation(comeback = Comeback(proposalToday.minusDays(8), 95)))
    }

    @Test fun proposalHarder() = capture("proposal-harder") {
        HomeWithProposal(
            listOf(
                hardWorkout(1, "Sweet spot 3 × 10", effort = 3),
                hardWorkout(4, "Threshold 3 × 8", effort = 4),
                hardWorkout(8, "Sweet spot 3 × 8", effort = 3),
            ),
        )
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun proposalEasierSmallPhone() = capture("proposal-easier-small", scrollTo = text(R.string.use_percent, 95)) {
        HomeWithProposal(struggles)
    }

    @Test fun workoutPlanEased() = capture("plan-workout-eased") {
        val actions = PlanActions({}, {}, {}, edit = {})
        WorkoutPlanScreen(intervals, ftpWatts = 250, trainerName = "DIRETO XR 0412", actions, intensityPercent = 95)
    }

    @Test fun settingsEasingBack() = capture(
        "settings-easing-back",
        scrollTo = text(R.string.end_easing_back),
        before = { tick(R.string.training) },
    ) {
        Settings(intensity = IntensitySetting(percent = 100, comebackPercent = 95))
    }

    private val planSettings = RiderSettings(ftpWatts = 250, weightKg = 75.0, minutesPerRide = 60)
    private val planStart = LocalDate.of(2027, 1, 4)

    private fun startedPlan(weeks: Int) = TrainingPlan.of(planSettings, planStart, weeks)

    /** Week 1 done, one ride in week 2. */
    private val planRides = listOf(
        PastRide(planStart, hardSeconds = 900),
        PastRide(planStart.plusDays(2), hardSeconds = 0),
        PastRide(planStart.plusDays(4), hardSeconds = 900),
        PastRide(planStart.plusDays(7), hardSeconds = 900),
    )

    @Test fun homePlan() = capture("home-plan") { HomeWithPlan(startedPlan(5), planStart.plusDays(9)) }

    @Test fun homePlanEasierWeek() = capture("home-plan-easier", scrollTo = text(R.string.training_plan)) {
        HomeWithPlan(startedPlan(4), planStart.plusDays(22))
    }

    @Test fun homePlanFinished() = capture("home-plan-finished", scrollTo = text(R.string.plan_over)) {
        HomeWithPlan(startedPlan(4), planStart.plusDays(29))
    }

    @Composable
    private fun HomeWithHealth(health: HealthData) {
        val today = planStart.plusDays(9)
        val rides = listOf(PastRide(today.minusDays(5), hardSeconds = 0))
        val advice = TrainingAdvisor.advise(planSettings, rides, null, today, health = health)
        HomeScreen(
            HomeContent(
                today = Today(null, advice, advice.workout?.let { WorkoutEntry(null, it) }, health = health),
            ),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    private fun outsideRide(daysAgo: Long, minutes: Int) =
        Activity(planStart.plusDays(9 - daysAgo), TimeSpan(0, minutes * 60_000L), isRide = true)

    @Test fun homeShortSleep() = capture("home-health-sleep") {
        HomeWithHealth(HealthData(listOf(outsideRide(2, 45)), lastNightSleep = 4.hours + 40.minutes))
    }

    @Test fun homeRaisedHeartRate() = capture("home-health-heart-rate") {
        HomeWithHealth(HealthData(restingHeartRate = RestingHeartRate(61, 51)))
    }

    @Test fun homeLongRideYesterday() = capture("home-health-ride") {
        HomeWithHealth(HealthData(listOf(outsideRide(1, 135))))
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeExercisedTodaySmallPhone() = capture("home-health-today-small") {
        HomeWithHealth(HealthData(listOf(outsideRide(0, 80))))
    }

    private fun settingsWithHealth(name: String, health: HealthSetting) =
        capture(name, before = { tick(R.string.health_connect) }) { Settings(health = health) }

    @Test fun settingsHealthOff() = settingsWithHealth("settings-health-off", HealthSetting(HealthAvailability.AVAILABLE))

    @Test fun settingsHealthOn() = settingsWithHealth(
        "settings-health-on",
        HealthSetting(HealthAvailability.AVAILABLE, isOn = true, setOf(HealthAccess.EXERCISE, HealthAccess.SLEEP)),
    )

    @Test fun settingsHealthMissing() =
        settingsWithHealth("settings-health-missing", HealthSetting(HealthAvailability.UNSUPPORTED))

    @Test fun planPreview() = capture("plan-preview") { Plan(null, planStart, emptyList()) }

    @Test fun planPreviewWeeks() = capture("plan-preview-weeks", tap = weeks(4), scrollTo = text(R.string.week_number, 4)) {
        Plan(null, planStart, emptyList())
    }

    @Test fun planRunning() = capture("plan-running") { Plan(startedPlan(5), planStart.plusDays(9)) }

    @Test fun planRunningWeeks() = capture("plan-running-weeks", scrollTo = text(R.string.week_number, 5)) {
        Plan(startedPlan(5), planStart.plusDays(9))
    }

    @Test fun planFinished() = capture("plan-finished") { Plan(startedPlan(4), planStart.plusDays(29)) }

    @Test fun planRestart() = capture("plan-restart", tap = text(R.string.restart_plan)) {
        Plan(startedPlan(5), planStart.plusDays(9))
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun planRunningSmallPhone() = capture("plan-running-small") { Plan(startedPlan(5), planStart.plusDays(9)) }

    @Test fun planSettingsChanged() = capture("plan-settings-changed") {
        Plan(startedPlan(5), planStart.plusDays(9), settings = planSettings.copy(minutesPerRide = 90))
    }

    @Test fun planMedicalClearance() = capture("plan-medical") {
        Plan(null, planStart, emptyList(), planSettings.copy(needsMedicalClearance = true))
    }

    @Composable
    private fun Plan(
        plan: TrainingPlan?,
        today: LocalDate,
        rides: List<PastRide> = planRides,
        settings: RiderSettings = planSettings,
    ) = PlanScreen(
        PlanContent(
            settings,
            plan,
            rides,
            today,
            FtpTest.entries.map { WorkoutEntry(null, WorkoutCatalogue.ftpTest(it), it) },
            TrainingAdvisor.advise(settings, rides, null, today, plan).today.reason,
        ),
        PlanScreenActions({}, {}, {}, {}),
    )

    @Composable
    private fun HomeWithPlan(plan: TrainingPlan, today: LocalDate) {
        val advice = TrainingAdvisor.advise(planSettings, planRides, Condition.GOOD, today, plan)
        HomeScreen(
            HomeContent(today = Today(Condition.GOOD, advice, advice.workout?.let { WorkoutEntry(null, it) }, plan)),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    @Test fun homeHistory() = capture("home-history") {
        val rides = listOf(sweetSpot.name, intervals.name, "Morning ride", "Albula from Filisur")
        val profiles = listOf(rideProfile(sweetSpot), rideProfile(intervals), emptyList(), rideProfile(sweetSpot))
        HomeScreen(
            HomeContent(sessions = List(4) { SessionEntry(it + 1L, rides[it], "${23 - 2 * it} Dec 2026", 50L + it, profiles[it]) }),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    @Test fun progress() = capture("progress") { ProgressScreen(progressContent) {} }

    @Test fun progressYear() = capture("progress-year", tap = text(R.string.one_year)) { ProgressScreen(progressContent) {} }

    @Test fun progressFtp() = capture("progress-ftp", tap = text(R.string.all_time), scrollTo = "215 W") { ProgressScreen(progressContent) {} }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun progressSmallPhone() = capture("progress-small") { ProgressScreen(progressContent) {} }

    @Test fun progressEmpty() = capture("progress-empty") {
        ProgressScreen(ProgressContent(TrainingWeek.upTo(LocalDate.of(2026, 12, 24), emptyList(), atLeast = 52))) {}
    }

    private val progressContent: ProgressContent
        get() {
            val today = LocalDate.of(2026, 12, 24)
            val random = Random(3)
            val rides = (0..400).filter { random.nextInt(7) < 3 }
                .map { today.minusDays(it.toLong()) to (30 + random.nextInt(60)).minutes }
            val watts = listOf(812, 604, 488, 371, 322, 291, 268, 249, 236)
            return ProgressContent(
                weeks = TrainingWeek.upTo(today, rides, atLeast = 52),
                bestWatts = RideStats.BEST_EFFORT_WINDOWS.zip(watts).toMap(),
                ftpChanges = listOf(
                    FtpChange(LocalDate.of(2025, 11, 9), 215),
                    FtpChange(LocalDate.of(2026, 2, 15), 232),
                    FtpChange(LocalDate.of(2026, 7, 1), 225),
                    FtpChange(LocalDate.of(2026, 10, 4), 250),
                ),
            )
        }

    private fun rideProfile(workout: Workout): List<Int> {
        val samples = List(workout.duration.inWholeSeconds.toInt()) {
            val percent = (WorkoutPlayback(workout, it.seconds).step.target as? FtpPercent)?.start ?: 48.0
            RideSample(it * 1000L, powerWatts = (percent * 2.5).toInt())
        }
        return RideStats.of(samples, ftpWatts = 250).profile
    }

    @Test fun workoutList() = capture("workout-list") {
        val entries = WorkoutCatalogue.workouts.map { WorkoutEntry(null, it.workout, kind = it.kind) }
        WorkoutListScreen(HomeContent(workouts = entries), listActions)
    }

    private val listActions = WorkoutListActions({}, {}, {}, { _, _ -> }, {})

    private val ownWorkouts = listOf(
        WorkoutEntry(1, intervals),
        WorkoutEntry(2, sweetSpot, folder = "Winter"),
        WorkoutEntry(3, intervals.copy(name = "Openers before the race"), folder = "Race week"),
    )

    private val folders = FolderChoice("Winter", listOf("Race week", "Winter")) {}

    @Test fun workoutListFolders() = capture("workout-list-folders") {
        WorkoutListScreen(HomeContent(workouts = ownWorkouts), listActions)
    }

    @Test fun editFolder() = capture("folder-edit", tap = text(R.string.edit), dialog = true) {
        WorkoutListScreen(HomeContent(workouts = ownWorkouts), listActions)
    }

    @Test fun ownWorkoutPlan() = capture("plan-workout-own") { OwnWorkoutPlan() }

    @Test fun chooseFolder() = capture("folder-choose", tap = "Winter", dialog = true) { OwnWorkoutPlan() }

    @Composable
    private fun OwnWorkoutPlan() = WorkoutPlanScreen(
        sweetSpot,
        ftpWatts = 250,
        trainerName = "DIRETO XR 0412",
        PlanActions({}, {}, {}, edit = {}),
        folder = folders,
    )

    private val overUnders = WorkoutCatalogue.of(WorkoutKind.THRESHOLD).last { it.workout.name.startsWith("Over") }.workout

    @Test fun overUndersPlan() = capture("plan-over-unders") {
        WorkoutPlanScreen(overUnders, ftpWatts = 250, trainerName = null, PlanActions({}, null, {}, edit = {}))
    }

    @Test fun overUndersEditor() = capture("workout-editor-over-unders") {
        WorkoutEditorScreen("Over-unders", overUnders.toBlocks(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutEditor() = capture("workout-editor") {
        WorkoutEditorScreen("Tuesday 4 × 4", WorkoutCatalogue.pick(WorkoutKind.VO2_MAX, 45).toBlocks(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutEditorEmpty() = capture("workout-editor-new") {
        WorkoutEditorScreen("", emptyList(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutPlan() = capture("plan-workout") {
        WorkoutPlanScreen(intervals, ftpWatts = 250, trainerName = "DIRETO XR 0412", PlanActions({}, {}, {}, edit = {}))
    }

    @Test fun routePlan() = capture("plan-route") {
        RoutePlanScreen(route, trainerDifficultyPercent = 50, trainerName = "DIRETO XR 0412", PlanActions({}, {}, {}))
    }

    @Test fun routePlanMap() = capture("plan-route-map") {
        RoutePlanScreen(route, trainerDifficultyPercent = 50, trainerName = null, PlanActions({}, {}, {}), fakeMap)
    }

    @Test fun settingsRouteRides() = capture("settings-route-rides", before = { tick(R.string.routes_and_map) }) {
        Settings()
    }

    @Test fun session() = capture("session") {
        SessionScreen(
            sweetSpot.name,
            "23 Dec 2026, 19:04",
            recordedSamples(),
            ftpWatts = 250,
            effort = 7,
            estimatedFtpWatts = 262,
            isImported = false,
            SessionActions({}, {}, {}, {}, {}),
        )
    }

    /** An outdoor ride from a bike computer without a power meter. */
    @Test fun importedSession() = capture("session-imported") {
        SessionScreen(
            "2026-06-14-09-02-11",
            "14 Jun 2026, 09:02",
            recordedSamples().map { it.copy(powerWatts = null, cadenceRpm = null, distanceMeters = it.recordedAtMs / 150.0) },
            ftpWatts = 250,
            effort = null,
            estimatedFtpWatts = null,
            isImported = true,
            SessionActions({}, {}, null, {}, {}),
        )
    }

    @Test fun homeEmpty() = capture("home-empty") { EmptyHome() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeEmptySmallPhone() = capture("home-empty-small") { EmptyHome() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun homeEmptySmallLandscape() = capture("home-empty-small-landscape") { EmptyHome() }

    @Composable
    private fun EmptyHome() =
        HomeScreen(HomeContent(), HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}))

    @Test fun trainerPicker() = capture("trainer-picker") {
        DevicePickerScreen(
            title = text(R.string.choose_trainer),
            hint = text(R.string.search_trainer_hint),
            withoutDevice = text(R.string.simulated_trainer),
            search = DeviceSearch.Searching(listOf(NearbyDevice("C4:12:9A:03:77:1E", "DIRETO XR 0412"))),
            actions = DevicePickerActions({}, {}, {}),
        )
    }

    @Test fun onboarding() = capture("onboarding-rider") { Onboarding() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun onboardingSmallPhone() = capture("onboarding-rider-small") { Onboarding() }

    @Test fun onboardingFtpUnknown() = capture("onboarding-ftp-unknown", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
    }) { Onboarding() }

    @Test fun onboardingTraining() = capture("onboarding-training", before = {
        type(R.string.weight_kg, "72")
        type(R.string.ftp_watts, "230")
        tap(R.string.next)
    }) { Onboarding() }

    @Test fun onboardingDevices() = capture("onboarding-devices", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
        tap(R.string.next)
        tap(R.string.next)
    }) { Onboarding() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun onboardingDevicesSmallPhone() = capture("onboarding-devices-small", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
        tap(R.string.next)
        tap(R.string.next)
    }) { Onboarding() }

    @Composable
    private fun Onboarding() = OnboardingScreen(null, null, OnboardingActions({}, {}, {}, { _, _ -> }))

    private fun weeks(count: Int) =
        RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.weeks, count, count)

    private fun type(label: Int, typed: String) = compose.onNodeWithText(text(label)).performTextInput(typed)

    private fun tap(label: Int) = compose.onNodeWithText(text(label)).performClick()

    /** Scrolls first: a tap on something below the fold is lost. */
    private fun tick(label: Int) = compose.onNodeWithText(text(label)).performScrollTo().performClick()

    @Test fun about() = capture("about") { AboutScreen {} }

    @Test fun settings() = capture("settings") { Settings() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun settingsSmallPhone() = capture("settings-small") { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun settingsSmallLandscape() = capture("settings-small-landscape") { Settings() }

    @Test fun settingsRider() = capture("settings-rider", before = { tick(R.string.rider_profile) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun settingsRiderSmallPhone() =
        capture("settings-rider-small", before = { tick(R.string.rider_profile) }) { Settings() }

    @Test fun settingsTraining() = capture("settings-training", before = { tick(R.string.training) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun settingsTrainingSmallLandscape() =
        capture("settings-training-small-landscape", before = { tick(R.string.training) }) { Settings() }

    @Test fun settingsBackup() = capture("settings-backup", before = { tick(R.string.backup) }) { Settings() }

    @Test fun settingsUnsaved() = capture("settings-unsaved", before = {
        tick(R.string.ride_and_sounds)
        tick(R.string.fan_reminder)
        tap(R.string.back)
    }) { Settings() }

    @Test fun settingsUnusable() = capture("settings-unusable", before = {
        tick(R.string.rider_profile)
        compose.onNodeWithText(text(R.string.ftp_watts)).performTextClearance()
        tap(R.string.back)
    }) { Settings() }

    @Test fun whatsNew() = capture("whats-new", before = { tick(R.string.whats_new) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun whatsNewSmallLandscape() =
        capture("whats-new-small-landscape", before = { tick(R.string.whats_new) }) { Settings() }

    @Composable
    private fun Settings(
        settings: RiderSettings = RiderSettings(ftpWatts = 250, weightKg = 75.0),
        intensity: IntensitySetting = IntensitySetting(),
        health: HealthSetting = HealthSetting(),
    ) = SettingsScreen(settings, SettingsActions({ _, _ -> }, {}, {}, {}), intensity, health)

    @Composable
    private fun WorkoutRide(
        loadState: LoadState,
        clock: RideClock = RideClock(18.minutes, standstill = Duration.ZERO),
        link: TrainerLink = TrainerLink.READY,
        telemetry: TrainerTelemetry = riding,
        isErgOn: Boolean = true,
        position: Duration = 18.minutes + 18.seconds,
        comfort: ComfortNotice? = null,
    ) = WorkoutRideScreen(
        WorkoutRideState(WorkoutPlayback(intervals, position, clock = clock), ftpWatts = 250, loadState, isErgOn),
        link,
        telemetry,
        rideActions,
        WorkoutActions({}, {}, {}),
        comfort,
    )

    private val free = FreeRideState(
        ftpWatts = 250,
        targetWatts = 260,
        clock = RideClock(24.minutes, standstill = Duration.ZERO),
        distanceMeters = 11_300.0,
        metersPerSecond = 6.4,
    )

    @Composable
    private fun FreeRide(
        state: FreeRideState,
        telemetry: TrainerTelemetry = riding,
        comfort: ComfortNotice? = null,
    ) = FreeRideScreen(state, TrainerLink.READY, telemetry, rideActions, FreeRideActions({}, {}), comfort)

    /** Stands in for the online map, which cannot run here. */
    private val fakeMap = fakeBackdrop(isTopo = false)

    private fun fakeBackdrop(isTopo: Boolean) =
        MapBackdrop(isTopo) { _, modifier -> Box(modifier.background(Color(0xFF17222E))) }

    @Composable
    private fun RouteRide(map: MapBackdrop? = null, isPaused: Boolean = false) = RouteRideScreen(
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
    )

    private fun recordedSamples(): List<RideSample> {
        val random = Random(1)
        return (0 until sweetSpot.duration.inWholeSeconds.toInt()).map { second ->
            val playback = WorkoutPlayback(sweetSpot, second.seconds)
            val percent = (playback.step.target as? FtpPercent)
                ?.let { it.start + (it.end - it.start) * (1 - playback.stepRemaining / playback.step.duration) } ?: 48.0
            RideSample(
                recordedAtMs = second * 1000L,
                powerWatts = (percent * 2.5 + random.nextInt(-9, 9)).toInt(),
                cadenceRpm = 90.0,
                heartRateBpm = (95 + percent * 0.65 * minOf(1.0, second / 700.0) + second / 400.0).toInt(),
            )
        }
    }

    private fun capture(
        name: String,
        tap: String? = null,
        scrollTo: String? = null,
        before: () -> Unit = {},
        dialog: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { BikeTrainerTheme(content) }
        before()
        // A text field in a dialog never counts as idle here: the clock is stepped by hand, and the
        // dialog's window is drawn directly, because capturing it would wait for idle.
        if (dialog) compose.mainClock.autoAdvance = false
        tap?.let { compose.onAllNodesWithText(it).onFirst().performClick() }
        if (dialog) {
            compose.mainClock.advanceTimeBy(1_000)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        }
        scrollTo?.let { compose.onNodeWithText(it).performScrollTo() }
        val folder = listOfNotNull("build/screenshots", language?.substringBefore('-')).joinToString("/")
        val file = File("$folder/$name.png").apply { parentFile?.mkdirs() }
        val picture = if (dialog) drawDialog() else compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drawDialog(): Bitmap {
        val window = assertNotNull(ShadowDialog.getLatestDialog()?.window).decorView
        return Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888).also { window.draw(Canvas(it)) }
    }
}

/** The same screens in German, where words are longer. */
class GermanScreenshotTest : ScreenshotTest() {
    override val language = "de-rDE"
}

private const val PORTRAIT = "w412dp-h892dp-port-xhdpi"
private const val LANDSCAPE = "w892dp-h412dp-land-xhdpi"
private const val SMALL_PHONE = "w360dp-h640dp-port-xhdpi"
private const val NARROW_PHONE = "w360dp-h800dp-port-xhdpi"
private const val SMALL_LANDSCAPE = "w640dp-h360dp-land-xhdpi"
/** A landscape phone once the system bars are taken off. */
private const val LOW_LANDSCAPE = "w914dp-h340dp-land-xhdpi"
