package io.github.tobiwan88.biketrainer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.biketrainer.ui.RideActions
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.launch

class SimulatedRideViewModel : ViewModel() {
    private val trainer = FtmsTrainer(SimulatedFtmsTransport())
    private val ride = WorkoutRide(trainer, demoWorkout, ftpWatts = 250)

    val rideState = ride.state
    val telemetry = trainer.telemetry
    val actions = RideActions(ride::pause, ride::resume, ride::skipStep, ride::adjustIntensity)

    init {
        viewModelScope.launch { trainer.stayConnected() }
        viewModelScope.launch { ride.run() }
    }

    private companion object {
        val demoWorkout = Workout(
            name = "Demo",
            steps = listOf(
                WorkoutStep(2.minutes, StepTarget.FtpPercent(50.0, 75.0)),
                WorkoutStep(3.minutes, StepTarget.FtpPercent(95.0)),
                WorkoutStep(2.minutes, StepTarget.FreeRide),
            ),
        )
    }
}
