package io.github.tobiwan88.velopace.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.HealthAccess
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.ui.home.HealthActions
import io.github.tobiwan88.velopace.ui.home.HealthAvailability
import io.github.tobiwan88.velopace.ui.home.HealthSetting
import io.github.tobiwan88.velopace.ui.home.HomeActions
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.HomeScreen
import io.github.tobiwan88.velopace.ui.home.SettingsActions
import io.github.tobiwan88.velopace.ui.home.SettingsScreen
import io.github.tobiwan88.velopace.ui.home.Today
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutListActions
import io.github.tobiwan88.velopace.ui.home.WorkoutListScreen
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanActions
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanContent
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanScreen
import io.github.tobiwan88.velopace.ui.theme.VeloPaceTheme
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.Reason
import io.github.tobiwan88.velopace.workout.plan.TrainingAdvisor
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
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
        TrainingPlanContent(settings, TrainingPlan.of(this.settings, start, 5), emptyList(), start, ftpTests, reason)

    private fun showPlan() = compose.setContent {
        VeloPaceTheme { TrainingPlanScreen(plan, TrainingPlanActions({}, {}, {}, {})) }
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

        plan = TrainingPlanContent(settings, TrainingPlan.of(settings, start, 5), emptyList(), start, ftpTests, Reason.NEXT_IN_WEEK, isHeldBack = true)

        compose.onNodeWithText("FTP ramp test").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `Health Connect is turned on and off from the settings`() {
        var health by mutableStateOf(HealthSetting(HealthAvailability.AVAILABLE))
        val asked = mutableListOf<String>()
        val actions = HealthActions({ asked += "on" }, { asked += "off" }, { asked += "allow" }, { asked += "manage" })
        compose.setContent {
            VeloPaceTheme { SettingsScreen(settings, SettingsActions({ _, _ -> }, {}, {}, {}, health = actions), health = health) }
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
        compose.setContent { VeloPaceTheme { HomeScreen(content, actions) } }
        assertEquals(emptyList(), answers)

        compose.onNodeWithText("Keep 100 %").performScrollTo().performClick()
        compose.onNodeWithText("Use 95 %").performScrollTo().performClick()

        assertEquals(listOf("decline" to proposal, "accept" to proposal), answers)
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `a comeback proposal leads to the import for rides made outdoors`() {
        var imports = 0
        val advice = TrainingAdvisor.advise(settings, emptyList(), null, start)
        val actions = HomeActions(
            {}, {}, {}, importFile = { imports++ }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
        val content = HomeContent(today = Today(null, advice, null, proposal = Proposal.EaseBackIn(30, 90)))
        compose.setContent { VeloPaceTheme { HomeScreen(content, actions) } }

        compose.onNodeWithText("Rode outdoors? Import those rides").performScrollTo().performClick()

        assertEquals(1, imports)
    }

    @Test
    fun `the workout list hides FTP tests without medical clearance`() {
        var content by mutableStateOf(HomeContent(ftpTests = ftpTests))
        compose.setContent { VeloPaceTheme { WorkoutListScreen(content, WorkoutListActions({}, {}, {}, { _, _ -> }, {})) } }
        compose.onNodeWithText("FTP ramp test").assertExists()

        content = content.copy(needsMedicalClearance = true)

        compose.onNodeWithText("FTP ramp test").assertDoesNotExist()
    }
}

private const val CHANGED = "Your training settings have changed. Restart the plan to use them."
