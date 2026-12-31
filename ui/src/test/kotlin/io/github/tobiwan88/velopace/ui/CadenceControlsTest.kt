package io.github.tobiwan88.velopace.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.velopace.ui.detail.RidePreparationActions
import io.github.tobiwan88.velopace.ui.detail.WorkoutPreparationScreen
import io.github.tobiwan88.velopace.workout.CadencePlan
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CadenceControlsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `start uses the selected cadence and drill`() {
        var selected: CadencePlan? = null
        compose.setContent {
            WorkoutPreparationScreen(
                WorkoutCatalogue.workouts.first().workout, 200, null,
                RidePreparationActions({}, null, {}),
                startWithCadence = { selected = it },
            )
        }
        compose.onNodeWithText("Cadence coaching").performScrollTo().performClick()
        compose.onAllNodesWithText("+5")[0].performScrollTo().performClick()
        compose.onNodeWithText("Spin drill", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Start").performClick()
        assertEquals(CadencePlan(85, 90, drill = true), selected)
    }
}
