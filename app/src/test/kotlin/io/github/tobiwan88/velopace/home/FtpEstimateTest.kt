package io.github.tobiwan88.velopace.home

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
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FtpEstimateTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication

    /** The view model then resumes where its data arrives, without waiting for the looper. */
    @Before
    fun runMainInPlace() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun restoreMain() = Dispatchers.resetMain()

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

    private fun opened(session: SessionEntity, samples: List<RideSample>, vararg events: RideEvent) = runBlocking {
        val id = app.database.sessions().addUnlessPresent(session, samples).sessionId
        events.forEach { app.database.sessions().record(id, it) }
        val viewModel = HomeViewModel(app)
        viewModel.openSession(id)
        withTimeout(10.seconds) { viewModel.destination.filterIsInstance<HomeDestination.Session>().first() }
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
