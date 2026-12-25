package io.github.tobiwan88.biketrainer.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.ui.home.OnboardingActions
import io.github.tobiwan88.biketrainer.ui.home.OnboardingScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class OnboardingTest {
    @get:Rule
    val compose = createComposeRule()

    private val finished = mutableListOf<Pair<RiderSettings, FtpTest?>>()
    private val restoration = StateRestorationTester(compose)

    private fun show() = restoration.setContent {
        BikeTrainerTheme {
            OnboardingScreen(null, null, OnboardingActions({}, {}, {}, { settings, test -> finished += settings to test }))
        }
    }

    private fun tap(label: String) = compose.onNodeWithText(label).performClick()

    private fun scrollAndTap(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    private fun type(label: String, text: String) =
        compose.onNodeWithText(label).performScrollTo().performTextInput(text)

    private fun enterRider() {
        type(WEIGHT, "72,5")
        type(FTP, "230")
    }

    @Test
    fun `the answers of all steps make up the profile`() {
        show()
        enterRider()
        tap("Next")
        tap("Stay fit")
        scrollAndTap(HEALTH)
        tap("Next")
        tap("Get started")

        val profile = RiderSettings(230, 72.5, goal = TrainingGoal.FITNESS, needsMedicalClearance = true)
        assertEquals(listOf(profile to null), finished.toList())
    }

    @Test
    fun `skipping at once stores a careful profile`() {
        show()
        tap("Skip setup")

        assertEquals(listOf(RiderSettings(ftpWatts = 150, weightKg = 75.0) to null), finished.toList())
    }

    @Test
    fun `skipping later keeps the answers given`() {
        show()
        enterRider()
        tap("Next")
        scrollAndTap(HEALTH)
        tap("Skip setup")

        assertEquals(listOf(RiderSettings(230, 72.5, needsMedicalClearance = true) to null), finished.toList())
    }

    @Test
    fun `an unknown FTP starts low and can lead to a test`() {
        show()
        type(WEIGHT, "80")
        scrollAndTap("I don’t know my FTP")
        tap("Next")
        tap("Next")
        scrollAndTap("FTP ramp test")

        assertEquals(listOf(RiderSettings(ftpWatts = 160, weightKg = 80.0) to FtpTest.RAMP), finished.toList())
    }

    @Test
    fun `no all-out test is offered without medical clearance`() {
        show()
        type(WEIGHT, "80")
        scrollAndTap("I don’t know my FTP")
        tap("Next")
        scrollAndTap(HEALTH)
        tap("Next")

        compose.onNodeWithText("FTP ramp test").assertDoesNotExist()
        compose.onNodeWithText("Wait until a doctor has cleared you.", substring = true).assertExists()
    }

    @Test
    fun `an unusable answer keeps the rider on the step`() {
        show()
        type(WEIGHT, "7")
        type(FTP, "230")

        compose.onNodeWithText("Weight must be between 30 and 250 kg").assertExists()
        compose.onNodeWithText("Next").assertIsNotEnabled()
    }

    @Test
    fun `what was typed survives going back and a recreated screen`() {
        show()
        enterRider()
        tap("Next")
        tap("Back")
        compose.onNodeWithText("230").assertExists()
        tap("Next")

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Step 2 of 3").assertExists()
        tap("Back")
        compose.onNodeWithText("72,5").assertExists()
    }

    private companion object {
        const val WEIGHT = "Weight in kg"
        const val FTP = "Functional threshold power (FTP) in watts"
        const val HEALTH = "I have heart, metabolic or kidney disease, or symptoms such as chest pain or fainting."
    }
}
