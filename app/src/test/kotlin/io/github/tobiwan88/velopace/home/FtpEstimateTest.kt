package io.github.tobiwan88.velopace.home

import android.os.Looper
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.storage.session.SessionEntity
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
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication

    private fun openedRampTest(simulated: Boolean): HomeDestination.Session {
        val start = 1_700_000_000_000 + if (simulated) 0 else 86_400_000
        val session = SessionEntity(
            title = "FTP ramp test",
            startedAtMs = start,
            endedAtMs = start + 600_000,
            ftpWatts = 200,
            weightKg = 75.0,
            ftpTest = FtpTest.RAMP.name,
            ftpTestCompleted = true,
            simulated = simulated,
        )
        val samples = List(600) { RideSample(start + it * 1000L, powerWatts = 200) }
        return opened(session, samples)
    }

    private fun opened(session: SessionEntity, samples: List<RideSample>): HomeDestination.Session {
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
    fun `a 20 minute test stopped half way through its effort offers no new FTP`() {
        val start = 1_700_200_000_000
        val session = SessionEntity(
            title = "FTP 20 minute test",
            startedAtMs = start,
            endedAtMs = start + 2_400_000,
            ftpWatts = 250,
            weightKg = 75.0,
            ftpTest = FtpTest.TWENTY_MINUTES.name,
        )
        val samples = List(2400) { RideSample(start + it * 1000L, powerWatts = if (it < 1800) 130 else 260) }

        assertNull(opened(session, samples).estimatedFtpWatts)
    }

    @Test
    fun `an FTP test on the simulated trainer offers no new FTP`() {
        assertEquals(150, openedRampTest(simulated = false).estimatedFtpWatts)
        assertNull(openedRampTest(simulated = true).estimatedFtpWatts)
    }
}
