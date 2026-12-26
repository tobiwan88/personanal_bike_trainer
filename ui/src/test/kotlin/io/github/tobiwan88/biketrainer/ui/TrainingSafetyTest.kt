package io.github.tobiwan88.biketrainer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.ui.home.HealthActions
import io.github.tobiwan88.biketrainer.ui.home.HealthAvailability
import io.github.tobiwan88.biketrainer.ui.home.HealthSetting
import io.github.tobiwan88.biketrainer.ui.home.HomeActions
import io.github.tobiwan88.biketrainer.ui.home.HomeContent
import io.github.tobiwan88.biketrainer.ui.home.HomeScreen
import io.github.tobiwan88.biketrainer.ui.home.SettingsActions
import io.github.tobiwan88.biketrainer.ui.home.SettingsScreen
import io.github.tobiwan88.biketrainer.ui.home.Today
import io.github.tobiwan88.biketrainer.ui.home.WorkoutEntry
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListActions
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanContent
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreenActions
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import io.github.tobiwan88.biketrainer.workout.plan.Proposal
import io.github.tobiwan88.biketrainer.workout.plan.TrainingAdvisor
import io.github.tobiwan88.biketrainer.workout.plan.Reason
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrainingSafetyTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings = RiderSettings(ftpWatts = 250, weightKg = 75.0)
    private val start = LocalDate.of(2027, 1, 4)
    private val ftpTests = FtpTest.entries.map { WorkoutEntry(null, WorkoutCatalogue.ftpTest(it), it) }

    private var plan by mutableStateOf(planContent(Reason.NEXT_IN_WEEK))

    private fun planContent(reason: Reason, settings: RiderSettings = this.settings) =
        PlanContent(settings, TrainingPlan.of(this.settings, start, 5), emptyList(), start, ftpTests, reason)

    private fun showPlan() = compose.setContent {
        BikeTrainerTheme { PlanScreen(plan, PlanScreenActions({}, {}, {}, {})) }
    }

    @Test
    fun `the plan offers FTP tests only on a day without a reason to hold back`() {
        showPlan()

        Reason.entries.forEach { reason ->
            plan = planContent(reason)
            val test = compose.onNodeWithText("FTP ramp test")
            if (reason == Reason.NEXT_IN_WEEK || reason == Reason.WEEK_DONE) test.assertExists() else test.assertDoesNotExist()
        }
    }

    @Test
    fun `the plan offers no FTP test while Health Connect holds back`() {
        showPlan()

        plan = PlanContent(settings, TrainingPlan.of(settings, start, 5), emptyList(), start, ftpTests, Reason.NEXT_IN_WEEK, isHeldBack = true)

        compose.onNodeWithText("FTP ramp test").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `Health Connect is turned on and off from the settings`() {
        var health by mutableStateOf(HealthSetting(HealthAvailability.AVAILABLE))
        val asked = mutableListOf<String>()
        val actions = HealthActions({ asked += "on" }, { asked += "off" }, { asked += "allow" }, { asked += "manage" })
        compose.setContent {
            BikeTrainerTheme { SettingsScreen(settings, SettingsActions({ _, _ -> }, {}, {}, {}, health = actions), health = health) }
        }
        fun tap(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

        tap("Health Connect")

        tap("Use Health Connect as a hint")
        compose.onNodeWithText("Allow access").assertDoesNotExist()
        health = health.copy(isOn = true, allowed = setOf(HealthAccess.SLEEP))
        compose.onNodeWithText("Allowed: sleep.").assertExists()
        tap("Allow access")
        tap("Use Health Connect as a hint")
        tap("Manage in Health Connect")

        assertEquals(listOf("on", "allow", "off", "manage"), asked)

        health = health.copy(allowed = emptySet())
        compose.onNodeWithText("No access, so nothing is read.").assertExists()
        health = HealthSetting(HealthAvailability.UNSUPPORTED)
        compose.onNodeWithText("Use Health Connect as a hint").assertDoesNotExist()
    }

    @Test
    fun `the plan says when its settings are no longer the rider's`() {
        showPlan()
        compose.onNodeWithText(CHANGED).assertDoesNotExist()

        plan = planContent(Reason.NEXT_IN_WEEK, settings.copy(minutesPerRide = 90))

        compose.onNodeWithText(CHANGED).assertExists()
    }

    @Test
    fun `the plan says when hard rides move up`() {
        showPlan()

        compose.onNodeWithText("Hard rides move up only after a week with a hard ride.", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `a proposal is shown with its numbers and only the tapped answer is reported`() {
        val proposal: Proposal = Proposal.Intensity(ProposalKind.EASIER, 100, 95, emptyList())
        val advice = TrainingAdvisor.advise(settings, emptyList(), null, start)
        val answers = mutableListOf<Pair<String, Proposal>>()
        val actions = HomeActions(
            {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
            acceptProposal = { answers += "accept" to it },
            declineProposal = { answers += "decline" to it },
        )
        val content = HomeContent(today = Today(null, advice, null, proposal = proposal))
        compose.setContent { BikeTrainerTheme { HomeScreen(content, actions) } }
        assertEquals(emptyList(), answers)

        compose.onNodeWithText("Keep 100 %").performScrollTo().performClick()
        compose.onNodeWithText("Use 95 %").performScrollTo().performClick()

        assertEquals(listOf("decline" to proposal, "accept" to proposal), answers)
    }

    @Test
    fun `the workout list hides FTP tests without medical clearance`() {
        var content by mutableStateOf(HomeContent(ftpTests = ftpTests))
        compose.setContent { BikeTrainerTheme { WorkoutListScreen(content, WorkoutListActions({}, {}, {}, { _, _ -> }, {})) } }
        compose.onNodeWithText("FTP ramp test").assertExists()

        content = content.copy(needsMedicalClearance = true)

        compose.onNodeWithText("FTP ramp test").assertDoesNotExist()
    }
}

private const val CHANGED = "Your training settings have changed. Restart the plan to use them."
