package io.github.tobiwan88.velopace.home

import android.os.Looper
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.record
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

    private fun opened(session: SessionEntity, samples: List<RideSample>, vararg events: RideEvent): HomeDestination.Session {
        val id = runBlocking {
            val id = app.database.sessions().addUnlessPresent(session, samples).sessionId
            events.forEach { app.database.sessions().record(id, it) }
            id
        }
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

        val opened = opened(session, samples)

        assertNull(opened.estimatedFtpWatts)
        assertEquals(FtpTest.TWENTY_MINUTES, opened.uncompletedTest)
    }

    @Test
    fun `what was ridden after a ramp ended does not raise its estimate`() {
        val start = 1_700_400_000_000
        val session = SessionEntity(
            title = "FTP ramp test",
            startedAtMs = start,
            endedAtMs = start + 900_000,
            ftpWatts = 200,
            weightKg = 75.0,
            ftpTest = FtpTest.RAMP.name,
            ftpTestCompleted = true,
        )
        // Given up after 600 s, then rested and sprinted.
        val samples = (0 until 600).map { RideSample(start + it * 1000L, powerWatts = 200) } +
            (700 until 900).map { RideSample(start + it * 1000L, powerWatts = 320) }
        val ended = RideEvent(RideEventType.TEST_EFFORT_ENDED, start + 610_000)

        val opened = opened(session, samples, ended)

        assertEquals(150, opened.estimatedFtpWatts)
        assertNull(opened.uncompletedTest)
    }

    @Test
    fun `an FTP test on the simulated trainer offers no new FTP`() {
        assertEquals(150, openedRampTest(simulated = false).estimatedFtpWatts)
        assertNull(openedRampTest(simulated = true).estimatedFtpWatts)
    }
}
