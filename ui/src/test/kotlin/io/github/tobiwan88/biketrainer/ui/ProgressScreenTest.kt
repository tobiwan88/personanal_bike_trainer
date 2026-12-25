package io.github.tobiwan88.biketrainer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import io.github.tobiwan88.biketrainer.domain.TrainingWeek
import io.github.tobiwan88.biketrainer.ui.progress.ProgressContent
import io.github.tobiwan88.biketrainer.ui.progress.ProgressScreen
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
    fun `tapping a week shows its riding time`() {
        val today = LocalDate.of(2026, 12, 24)
        val rides = listOf(today.minusWeeks(11) to 75.minutes, today to 40.minutes)
        compose.setContent { ProgressScreen(ProgressContent(TrainingWeek.upTo(today, rides, atLeast = 52))) {} }
        compose.onNodeWithText("Dec 21, 2026: 40 min").assertIsDisplayed()

        compose.onNodeWithContentDescription("Riding time per week").performTouchInput { click(centerLeft) }

        compose.onNodeWithText("Oct 5, 2026: 75 min").assertIsDisplayed()
    }
}
