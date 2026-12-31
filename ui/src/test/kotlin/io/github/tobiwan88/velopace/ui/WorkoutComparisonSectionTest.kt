package io.github.tobiwan88.velopace.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.velopace.domain.IntervalReview
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.WorkoutComparison
import io.github.tobiwan88.velopace.ui.detail.WorkoutComparisonSection
import kotlin.test.Test
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutComparisonSectionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `steps align even after a skip and each ride uses its own FTP`() {
        val previous = PreviousWorkout(1, 1000, 200, 6)
        var selected: PreviousWorkout? = previous
        val steps = listOf(IntervalReview(1, 200, 200, false), IntervalReview(2, 200, 210, false))
        val comparison = WorkoutComparison(previous, listOf(steps.first().copy(skipped = true), steps.last()))
        compose.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutComparisonSection(listOf(previous), comparison, { selected = it }, steps, 250, 7) }
        }
        compose.onNodeWithText("Skipped").assertExists()
        compose.onNodeWithText("210 · 84%").assertExists()
        compose.onNodeWithText("210 · 105%").assertExists()
        compose.onNodeWithText("End comparison").performScrollTo().performClick()
        assertNull(selected)
    }
}
