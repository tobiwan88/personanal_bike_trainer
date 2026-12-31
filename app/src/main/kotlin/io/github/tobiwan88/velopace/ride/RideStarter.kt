package io.github.tobiwan88.velopace.ride

import android.content.Context
import io.github.tobiwan88.velopace.BuildConfig
import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.Ride
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.ftms.FtmsTrainer
import io.github.tobiwan88.velopace.heartrate.HeartRateStrap
import io.github.tobiwan88.velopace.power.withPowerMeter
import io.github.tobiwan88.velopace.route.GradeSettings
import io.github.tobiwan88.velopace.route.RouteRide
import io.github.tobiwan88.velopace.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.trainer.BluetoothTrainer
import io.github.tobiwan88.velopace.workout.CadencePlan
import io.github.tobiwan88.velopace.workout.FreeRide
import io.github.tobiwan88.velopace.workout.WorkoutRide

/** Puts a ride together with the remembered devices and starts it. Without a trainer, the simulated one is ridden. */
class RideStarter(
    private val context: Context,
    private val devices: DevicePreferences,
    private val controller: RideController,
) {
    fun startWorkout(
        workout: Workout,
        workoutId: Long?,
        ftpTest: FtpTest?,
        intensityPercent: Int,
        settings: RiderSettings,
        cadencePlan: CadencePlan? = null,
    ) = start(workout.name, settings, matchPower = true, workoutId = workoutId, ftpTest = ftpTest) {
        WorkoutRide(it, workout, settings.ftpWatts, intensityPercent = intensityPercent, ftpTest = ftpTest, cadencePlan = cadencePlan)
    }

    fun startRoute(route: Route, routeId: Long, settings: RiderSettings) =
        start(route.name, settings, routeId = routeId) {
            RouteRide(it, route, settings.weightKg, settings.gradeSettings())
        }

    fun startFreeRide(settings: RiderSettings) = start(FreeRide.TITLE, settings) {
        FreeRide(it, settings.weightKg, settings.ftpWatts, settings.gradeSettings())
    }

    private fun start(
        title: String,
        settings: RiderSettings,
        workoutId: Long? = null,
        routeId: Long? = null,
        ftpTest: FtpTest? = null,
        matchPower: Boolean = false,
        createRide: (Trainer) -> Ride,
    ) {
        val trainerAddress = devices.trainer.device.value?.address
        val meter = devices.meter.device.value?.address?.takeIf { matchPower && it != trainerAddress }
        val trainer = trainerAddress?.let {
            val bike = BluetoothTrainer(context, it, settings.weightKg)
            if (meter == null) bike else bike.withPowerMeter(context, meter)
        }
            ?: FtmsTrainer(SimulatedFtmsTransport())
        val strap = devices.strap.device.value?.let { HeartRateStrap(context, it.address) }
        controller.start(
            ActiveRide(createRide(trainer), trainer, strap, settings),
            SessionEntity(
                title = title,
                startedAtMs = System.currentTimeMillis(),
                workoutId = workoutId,
                routeId = routeId,
                ftpWatts = settings.ftpWatts,
                weightKg = settings.weightKg,
                ftpTest = ftpTest?.name,
                simulated = trainerAddress == null,
                appVersion = BuildConfig.VERSION_NAME,
            ),
        )
    }
}

private fun RiderSettings.gradeSettings() = GradeSettings(
    difficultyPercent = trainerDifficultyPercent,
    smoothingMeters = gradeSmoothingMeters,
    maxGradePercent = maxGradePercent,
)
