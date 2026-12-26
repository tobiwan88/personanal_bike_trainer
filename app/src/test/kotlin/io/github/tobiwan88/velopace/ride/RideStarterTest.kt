package io.github.tobiwan88.velopace.ride

import android.app.Application
import io.github.tobiwan88.velopace.BuildConfig
import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RideStarterTest {
    private val app = RuntimeEnvironment.getApplication()
    private val database = TrainingDatabase.open(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val controller = RideController(app, database.sessions(), scope)

    @After
    fun endRides() = scope.cancel()

    @Test
    fun `without a remembered trainer the ride is on the simulated one`(): Unit = runBlocking {
        val starter = RideStarter(app, DevicePreferences(app), controller)
        val sessions = database.sessions()

        starter.startFreeRide(RiderSettings(ftpWatts = 230, weightKg = 72.0))
        val riding = withTimeout(Timeout) { controller.active.filterNotNull().first() }

        assertEquals(230, riding.settings.ftpWatts)
        riding.ride.pause()
        val events = withTimeout(Timeout) {
            database.invalidationTracker.createFlow("ride_events")
                .map { sessions.events(FIRST_SESSION) }
                .first { it.isNotEmpty() }
        }

        assertEquals(RideEventType.PAUSED, events.single().type)
        assertEquals(BuildConfig.VERSION_NAME, sessions.find(FIRST_SESSION)?.appVersion)
        controller.stop()
        withTimeout(Timeout) { controller.active.first { it == null } }
    }

    private companion object {
        const val FIRST_SESSION = 1L
        val Timeout = 10.seconds
    }
}
