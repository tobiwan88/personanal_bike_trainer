package io.github.tobiwan88.velopace.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.TrainingInsights
import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import io.github.tobiwan88.velopace.ui.progress.ProgressScreen
import java.time.LocalDate
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `report switches weeks without changing the current profile`() {
        val today = LocalDate.of(2026, 12, 24)
        val ride = RideRecord(0, today, "Ride", 40.minutes, mapOf(5.minutes to 241), trainingLoad = 57)
        val insights = TrainingInsights.of(listOf(ride, ride.copy(day = today.minusWeeks(1), trainingLoad = 32)), today)
        compose.setContent { ProgressScreen(ProgressContent(insights = insights)) {} }
        compose.onNodeWithText("57").assertIsDisplayed()
        compose.onNodeWithText("Last week").performClick()
        compose.onNodeWithText("32").assertIsDisplayed()
        compose.onNodeWithText("241 W").assertExists()
    }

    @Test
    fun `tapping a week shows its riding time`() {
        val today = LocalDate.of(2026, 12, 24)
        val rides = listOf(today.minusWeeks(11) to 75.minutes, today to 40.minutes)
        compose.setContent { ProgressScreen(ProgressContent(TrainingWeek.upTo(today, rides, atLeast = 52))) {} }
        compose.onNodeWithText("Dec 21, 2026: 40 min").assertIsDisplayed()

        compose.onNodeWithContentDescription("Riding time per week").performTouchInput { click(centerLeft) }

        compose.onNodeWithText("Oct 5, 2026: 75 min").assertIsDisplayed()
    }
}
