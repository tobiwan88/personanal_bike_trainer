package io.github.tobiwan88.biketrainer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.ui.chart.MapBackdrop
import io.github.tobiwan88.biketrainer.ui.detail.PlanActions
import io.github.tobiwan88.biketrainer.ui.detail.RoutePlanScreen
import io.github.tobiwan88.biketrainer.ui.home.SettingsActions
import io.github.tobiwan88.biketrainer.ui.home.SettingsScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class AboutTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) {
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        compose.setContent { CompositionLocalProvider(LocalUriHandler provides browser) { BikeTrainerTheme(content) } }
    }

    private fun tap(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    @Test
    fun `every licence is shown, and settings keep what was typed`() {
        show { SettingsScreen(RiderSettings(ftpWatts = 250, weightKg = 75.0), SettingsActions({ _, _ -> }, {}, {}, {})) }
        tap("Rider profile")
        compose.onNodeWithText("250").performTextReplacement("260")
        compose.onNodeWithText("Back").performClick()
        tap("About")

        val licences = mapOf(
            "Bike Trainer" to "Apache License",
            "Android and Java libraries" to "Mozilla Public License",
            "MapLibre map library" to "Redistributions in binary form",
            "Roboto Condensed font" to "SIL OPEN FONT LICENSE Version 1.1",
        )
        licences.forEach { (title, text) ->
            tap(title)
            compose.onAllNodes(hasText(text, substring = true))[0].assertExists()
            compose.onNodeWithText("Back").performClick()
        }
        compose.onNodeWithText("Back").performClick()

        tap("Rider profile")
        compose.onNodeWithText("260").assertExists()
    }

    @Test
    fun `the map attribution leads to the OpenStreetMap copyright page`() {
        val route = Route("Loop", listOf(RoutePoint(46.6, 9.6, 0.0, 500.0), RoutePoint(46.61, 9.61, 1000.0, 520.0)))
        show { RoutePlanScreen(route, 50, null, PlanActions({}, null, back = {}), map = MapBackdrop { _, _ -> }) }

        compose.onNodeWithText("Data from OpenStreetMap", substring = true)
            .performScrollTo()
            .performFirstLinkClick { (it.item as LinkAnnotation.Url).url.endsWith("copyright") }

        assertEquals(listOf("https://www.openstreetmap.org/copyright"), opened)
    }
}
