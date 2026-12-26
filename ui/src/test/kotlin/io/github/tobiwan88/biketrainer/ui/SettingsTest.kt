package io.github.tobiwan88.biketrainer.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.ui.home.Releases
import io.github.tobiwan88.biketrainer.ui.home.SettingsActions
import io.github.tobiwan88.biketrainer.ui.home.SettingsScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class SettingsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = RiderSettings(ftpWatts = 250, weightKg = 75.0)
    private val saved = mutableListOf<Pair<RiderSettings, Int>>()
    private var leftCount = 0

    private fun showSettings() = compose.setContent {
        val actions = SettingsActions({ edited, intensity -> saved += edited to intensity }, {}, {}, { leftCount++ })
        BikeTrainerTheme { SettingsScreen(settings, actions) }
    }

    private fun tap(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    private fun press(label: String) = compose.onNodeWithText(label).performClick()

    private fun goBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `changes from several pages are saved together`() {
        showSettings()
        compose.onNodeWithText("Save").assertDoesNotExist()

        tap("Rider profile")
        compose.onNodeWithText("250").performTextReplacement("265")
        press("Back")
        tap("Training")
        tap("Stay fit")
        tap("95 %")
        press("Back")
        tap("Ride and sounds")
        tap("Remind me once of the fan, after 5 minutes.")
        press("Back")
        compose.onNodeWithText("Changes are not saved yet.").assertExists()
        press("Save")

        val (edited, intensity) = saved.single()
        assertEquals(265, edited.ftpWatts)
        assertEquals("FITNESS", edited.goal.name)
        assertEquals(false, edited.fanReminder)
        assertEquals(95, intensity)
    }

    @Test
    fun `the system back button leads from a page to the menu and keeps what was typed`() {
        showSettings()
        tap("Rider profile")
        compose.onNodeWithText("250").performTextReplacement("")

        goBack()
        compose.onNodeWithText("Rider profile").assertExists()
        compose.onNodeWithText("Enter your FTP").assertExists()
        assertEquals(0, leftCount)

        press("Back")
        assertEquals(1, leftCount)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `every release has its notes in both languages, short enough for the stores`() {
        listOf("en", "de").forEach { language ->
            RuntimeEnvironment.setQualifiers("+$language")
            val resources = RuntimeEnvironment.getApplication().resources
            Releases.forEach {
                val notes = resources.openRawResource(it.notes).bufferedReader().use { reader -> reader.readText() }
                assertTrue(notes.isNotBlank() && notes.length <= 500, "${it.version} in $language: ${notes.length}")
            }
        }
    }
}
