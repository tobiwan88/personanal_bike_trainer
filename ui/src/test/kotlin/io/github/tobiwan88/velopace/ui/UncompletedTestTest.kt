package io.github.tobiwan88.velopace.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.ui.detail.SessionActions
import io.github.tobiwan88.velopace.ui.detail.SessionScreen
import io.github.tobiwan88.velopace.ui.theme.VeloPaceTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class UncompletedTestTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(test: FtpTest) = compose.setContent {
        VeloPaceTheme {
            SessionScreen(
                "FTP ramp test",
                "23 Dec 2026, 19:04",
                emptyList(),
                ftpWatts = 250,
                effort = null,
                estimatedFtpWatts = null,
                isImported = false,
                SessionActions({}, {}, {}, {}, {}),
                uncompletedTest = test,
            )
        }
    }

    @Test
    fun `an uncompleted ramp says why there is no estimate and what to change`() {
        show(FtpTest.RAMP)

        compose.onNodeWithText("Test not completed, so no estimate. Next time, start with a lower FTP.").assertExists()
    }

    @Test
    fun `an uncompleted 20 minute test says why there is no estimate`() {
        show(FtpTest.TWENTY_MINUTES)

        compose.onNodeWithText("Test not completed, so no estimate").assertExists()
    }
}
