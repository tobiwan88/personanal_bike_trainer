package io.github.tobiwan88.velopace.ride

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.database.SQLException
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.ftms.FtmsTrainer
import io.github.tobiwan88.velopace.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.session.SessionDao
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.record
import io.github.tobiwan88.velopace.workout.FreeRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Without the app's own controller, which would recover sessions of its own accord.
@Config(sdk = [35], application = Application::class)
class RideControllerTest {
    private val app = RuntimeEnvironment.getApplication()
    private val database = TrainingDatabase.open(app)
    private val sessions = database.sessions()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun endRides() = scope.cancel()

    @Test
    fun `a ride started during the startup recovery waits for it`(): Unit = runBlocking {
        val interrupted = sessions.addOpen(SAMPLE_START)
        val recovery = CompletableDeferred<Unit>()
        val controller = controller(
            object : SessionDao by sessions {
                override suspend fun recoverOpenSessions() {
                    recovery.await()
                    sessions.recoverOpenSessions()
                }
            },
        )

        controller.start(freeRide(), session())
        assertNull(controller.active.value)
        recovery.complete(Unit)
        controller.awaitRiding()

        assertEquals(SAMPLE_START, sessions.find(interrupted)?.endedAtMs)
    }

    @Test
    fun `a ride whose service cannot start leaves no open session behind`(): Unit = runBlocking {
        shadowOf(app).grantPermissions(BLUETOOTH_CONNECT)
        val context = object : ContextWrapper(app) {
            override fun startForegroundService(service: Intent): ComponentName =
                throw IllegalStateException("Not allowed from the background")
        }
        val closed = CompletableDeferred<Unit>()
        val controller = controller(
            object : SessionDao by sessions {
                override suspend fun closeOpenSessions() {
                    sessions.closeOpenSessions()
                    closed.complete(Unit)
                }
            },
            context,
        )

        controller.start(freeRide(), session())
        withTimeout(Timeout) { closed.await() }
        controller.awaitEnd()

        assertNull(sessions.find(1))
    }

    @Test
    fun `a ride that cannot be saved still ends`(): Unit = runBlocking {
        val controller = controller(
            object : SessionDao by sessions {
                override suspend fun closeOpenSessions() = throw SQLException("Disk full")
            },
        )
        controller.start(freeRide(), session())
        controller.awaitRiding()

        controller.stop()

        controller.awaitEnd()
    }

    private fun controller(sessions: SessionDao, context: Context = app) = RideController(context, sessions, scope)

    private fun freeRide(): ActiveRide {
        val settings = RiderSettings(ftpWatts = 230, weightKg = 72.0)
        val trainer = FtmsTrainer(SimulatedFtmsTransport())
        return ActiveRide(FreeRide(trainer, settings.weightKg, settings.ftpWatts), trainer, null, settings)
    }

    private fun session() = SessionEntity(title = "Ride", startedAtMs = SAMPLE_START + 60_000, ftpWatts = 230, weightKg = 72.0)

    /** A session as the app being killed leaves it behind. */
    private suspend fun SessionDao.addOpen(startMs: Long): Long {
        val id = insert(SessionEntity(title = "Interrupted", startedAtMs = startMs, ftpWatts = 230, weightKg = 72.0))
        record(id, RideSample(startMs, powerWatts = 200))
        return id
    }

    private suspend fun RideController.awaitRiding() = withTimeout(Timeout) { active.first { it != null } }

    private suspend fun RideController.awaitEnd() = withTimeout(Timeout) { active.first { it == null } }

    private companion object {
        const val SAMPLE_START = 1_700_000_000_000
        val Timeout = 10.seconds
    }
}
