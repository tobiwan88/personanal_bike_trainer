package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.runtime.Composable
import io.github.tobiwan88.velopace.domain.Activity
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Comeback
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.HealthData
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RestingHeartRate
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideStats
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.StepTarget.FtpPercent
import io.github.tobiwan88.velopace.domain.TimeSpan
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.HomeActions
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.HomeScreen
import io.github.tobiwan88.velopace.ui.home.RouteEntry
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.Today
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import io.github.tobiwan88.velopace.workout.plan.AdaptationInput
import io.github.tobiwan88.velopace.workout.plan.AdaptationRules
import io.github.tobiwan88.velopace.workout.plan.TrainingAdvisor
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.robolectric.annotation.Config

open class HomeScreenshotTest : ScreenshotTest() {
    @Test fun home() = capture("home") { FullHome() }

    @Test
    @Config(qualifiers = TABLET_LANDSCAPE)
    fun homeTabletLandscape() = capture("home-tablet-landscape") { FullHome() }

    @Test
    @Config(qualifiers = TABLET_PORTRAIT)
    fun homeTabletPortrait() = capture("home-tablet-portrait") { FullHome() }

    @Composable
    private fun FullHome() = HomeScreen(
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
                SessionEntry(2, sweetSpot.name, LocalDate.of(2026, 12, 23), "23 Dec 2026", 3000),
                SessionEntry(1, route.name, LocalDate.of(2026, 12, 20), "20 Dec 2026", 4260),
            ),
        ),
        HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
    )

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
            HomeContent(sessions = List(4) { SessionEntry(it + 1L, rides[it], LocalDate.of(2026, 12, 23 - 2 * it), "${23 - 2 * it} Dec 2026", (50L + it) * 60, profiles[it]) }),
            HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }

    private fun rideProfile(workout: Workout): List<Int> {
        val samples = List(workout.duration.inWholeSeconds.toInt()) {
            val percent = (WorkoutPlayback(workout, it.seconds).step.target as? FtpPercent)?.start ?: 48.0
            RideSample(it * 1000L, powerWatts = (percent * 2.5).toInt())
        }
        return RideStats.of(samples, ftpWatts = 250).profile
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
}

/** The same screens in German, where words are longer. */
class GermanHomeScreenshotTest : HomeScreenshotTest() {
    override val language = GERMAN
}
