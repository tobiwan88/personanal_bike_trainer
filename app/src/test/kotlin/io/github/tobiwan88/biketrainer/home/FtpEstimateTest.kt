package io.github.tobiwan88.biketrainer.home

import android.os.Looper
import io.github.tobiwan88.biketrainer.BikeTrainerApplication
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FtpEstimateTest {
    private val app = RuntimeEnvironment.getApplication() as BikeTrainerApplication

    private fun openedRampTest(simulated: Boolean): HomeDestination.Session {
        val start = 1_700_000_000_000 + if (simulated) 0 else 86_400_000
        val session = SessionEntity(
            title = "FTP ramp test",
            startedAtMs = start,
            endedAtMs = start + 600_000,
            ftpWatts = 200,
            weightKg = 75.0,
            ftpTest = FtpTest.RAMP.name,
            simulated = simulated,
        )
        val samples = List(600) { RideSample(start + it * 1000L, powerWatts = 200) }
        val id = runBlocking { app.database.sessions().addUnlessPresent(session, samples).sessionId }
        val viewModel = HomeViewModel(app)
        viewModel.openSession(id)
        val deadline = System.currentTimeMillis() + 10_000
        while (viewModel.destination.value !is HomeDestination.Session && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return viewModel.destination.value as HomeDestination.Session
    }

    @Test
    fun `an FTP test on the simulated trainer offers no new FTP`() {
        assertEquals(150, openedRampTest(simulated = false).estimatedFtpWatts)
        assertNull(openedRampTest(simulated = true).estimatedFtpWatts)
    }
}
