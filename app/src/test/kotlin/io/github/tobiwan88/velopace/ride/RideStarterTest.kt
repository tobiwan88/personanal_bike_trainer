package io.github.tobiwan88.velopace.ride

import android.os.Looper
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.domain.RiderSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RideStarterTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication

    @Test
    fun `without a remembered trainer the ride is on the simulated one`() {
        val starter = RideStarter(app, DevicePreferences(app), app.rideController)

        starter.startFreeRide(RiderSettings(ftpWatts = 230, weightKg = 72.0))
        val deadline = System.currentTimeMillis() + 10_000
        while (app.rideController.active.value == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }

        val riding = assertNotNull(app.rideController.active.value)
        assertEquals(230, riding.settings.ftpWatts)
        app.rideController.stop()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
