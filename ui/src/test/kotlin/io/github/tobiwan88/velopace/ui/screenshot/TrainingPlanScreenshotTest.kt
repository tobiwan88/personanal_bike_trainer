package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.onNodeWithText
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanActions
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanContent
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanScreen
import io.github.tobiwan88.velopace.workout.plan.TrainingAdvisor
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import java.time.LocalDate
import kotlin.test.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

open class TrainingPlanScreenshotTest : ScreenshotTest() {
    @Test fun planPreview() = capture("plan-preview") { Plan(null, planStart, emptyList()) }

    @Test fun planPreviewWeeks() = capture("plan-preview-weeks", tap = weeks(4), scrollTo = text(R.string.week_number, 4)) {
        Plan(null, planStart, emptyList())
    }

    @Test fun planRunning() {
        capture("plan-running") { Plan(startedPlan(5), planStart.plusDays(9)) }
        tap(R.string.restart_plan)
        compose.onNodeWithText(text(R.string.restart_plan_question)).assertExists()
        snapshot("plan-restart")
    }

    @Test fun planFinished() = capture("plan-finished") { Plan(startedPlan(4), planStart.plusDays(29)) }

    @Test fun planRunningWeeks() = capture("plan-running-weeks", scrollTo = text(R.string.week_number, 5)) {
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
    ) = TrainingPlanScreen(
        TrainingPlanContent(
            settings,
            plan,
            rides,
            today,
            FtpTest.entries.map { WorkoutEntry(null, WorkoutCatalogue.ftpTest(it), it) },
            TrainingAdvisor.advise(settings, rides, null, today, plan).today.reason,
        ),
        TrainingPlanActions({}, {}, {}, {}),
    )

    private fun weeks(count: Int) =
        RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.weeks, count, count)
}

/** The same screens in German, where words are longer. */
class GermanTrainingPlanScreenshotTest : TrainingPlanScreenshotTest() {
    override val language = GERMAN
}
