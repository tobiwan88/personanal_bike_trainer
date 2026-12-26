package io.github.tobiwan88.velopace.home

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.ui.theme.VeloPaceTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class SettingsRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `settings only open once the chosen intensity is known`() {
        val viewModel = HomeViewModel(RuntimeEnvironment.getApplication() as Application)
        var intensity by mutableStateOf<WorkoutIntensity?>(null)
        compose.setContent {
            VeloPaceTheme {
                SettingsRoute(viewModel, RiderSettings(ftpWatts = 250, weightKg = 75.0), intensity, emptyList(), restartApp = {})
            }
        }
        compose.onNodeWithText("Training").assertDoesNotExist()

        intensity = WorkoutIntensity(chosen = 90)

        compose.onNodeWithText("Training").performScrollTo().performClick()
        compose.onNodeWithText("90 %").performScrollTo().assertIsSelected()
    }
}
