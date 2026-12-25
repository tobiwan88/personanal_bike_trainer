package io.github.tobiwan88.biketrainer.route

import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RideClock
import io.github.tobiwan88.biketrainer.domain.RideState
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.driveRide
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

data class RouteRideState(
    val route: Route,
    override val clock: RideClock = RideClock(),
    override val load: TrainerLoad = TrainerLoad.Free,
    override val distanceMeters: Double = 0.0,
    override val gradePercent: Double = 0.0,
    val metersPerSecond: Double = 0.0,
    val difficultyPercent: Int = 50,
) : RideState {
    override val speedKph: Double get() = metersPerSecond * 3.6
    override val isFinished: Boolean get() = distanceMeters >= route.distanceMeters
    val remainingMeters: Double get() = route.distanceMeters - distanceMeters
}

class RouteRide(
    private val trainer: Trainer,
    route: Route,
    riderWeightKg: Double,
    private val gradeSettings: GradeSettings = GradeSettings(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : Ride {
    private val gradeSimulation = GradeSimulation(route, gradeSettings)
    private val bike = VirtualBike(riderWeightKg)

    private val mutableState = MutableStateFlow(RouteRideState(route, difficultyPercent = gradeSettings.difficultyPercent))
    override val state: StateFlow<RouteRideState> = mutableState.asStateFlow()

    override suspend fun run() = trainer.driveRide(timeSource, ::tick)

    override fun pause() = mutableState.update { it.copy(clock = it.clock.copy(isPaused = true)) }

    override fun resume() = mutableState.update { it.copy(clock = it.clock.copy(isPaused = false)) }

    /** Makes the climbs of this ride feel steeper or flatter. */
    fun adjustDifficulty(direction: Int) = mutableState.update {
        it.copy(difficultyPercent = (it.difficultyPercent + direction * DIFFICULTY_STEP_PERCENT).coerceIn(0, 100))
    }

    private fun tick(elapsed: Duration, linkReady: Boolean): Boolean {
        val telemetry = trainer.telemetry.value
        val next = mutableState.updateAndGet { it.advance(elapsed, linkReady, telemetry) }
        trainer.apply(next.load)
        return next.isFinished
    }

    private fun RouteRideState.advance(elapsed: Duration, linkReady: Boolean, telemetry: TrainerTelemetry): RouteRideState {
        val nextClock = clock.advance(elapsed, linkReady, telemetry.isPedaling)
        if (nextClock.isHalted) return copy(clock = nextClock, load = TrainerLoad.Free, metersPerSecond = 0.0)

        val nextSpeed = bike.nextSpeed(metersPerSecond, telemetry.powerWatts ?: 0, gradePercent, elapsed)
        val travelled = nextSpeed * elapsed.toDouble(DurationUnit.SECONDS)
        val nextDistance = (distanceMeters + travelled).coerceAtMost(route.distanceMeters)
        val nextGrade = gradeSimulation.smoothedGradeAt(nextDistance)
        val trainerGrade = gradeSettings.copy(difficultyPercent = difficultyPercent).loadFor(nextGrade)
        return copy(
            clock = nextClock,
            load = if (linkReady) trainerGrade else TrainerLoad.Free,
            distanceMeters = nextDistance,
            gradePercent = nextGrade,
            metersPerSecond = nextSpeed,
        )
    }
}

private const val DIFFICULTY_STEP_PERCENT = 10
