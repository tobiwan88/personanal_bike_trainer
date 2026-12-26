package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.Ride
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.RideState
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.driveRide
import io.github.tobiwan88.velopace.route.GradeSettings
import io.github.tobiwan88.velopace.route.VirtualBike
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

enum class FreeRideMode { GRADE, POWER }

/** [chosenGradePercent] and [targetWatts] are both kept, so that switching the mode returns to them. */
data class FreeRideState(
    val ftpWatts: Int,
    val targetWatts: Int,
    val mode: FreeRideMode = FreeRideMode.GRADE,
    val chosenGradePercent: Int = 0,
    override val clock: RideClock = RideClock(),
    val loadState: LoadState = LoadState.LinkLost,
    override val distanceMeters: Double = 0.0,
    val metersPerSecond: Double = 0.0,
) : RideState {
    override val load: TrainerLoad get() = loadState.load
    override val isFinished: Boolean get() = false
    override val speedKph: Double get() = metersPerSecond * 3.6

    /** With fixed watts the road counts as flat and no grade is recorded. */
    override val gradePercent: Double? get() = chosenGradePercent.toDouble().takeIf { mode == FreeRideMode.GRADE }
}

/** A ride without a route or a plan: the rider sets the grade or the watts and ends it at will. */
class FreeRide(
    private val trainer: Trainer,
    riderWeightKg: Double,
    ftpWatts: Int,
    private val gradeSettings: GradeSettings = GradeSettings(),
    private val loadController: LoadController = LoadController(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : Ride {
    private val bike = VirtualBike(riderWeightKg)

    private val mutableState = MutableStateFlow(FreeRideState(ftpWatts, easyWatts(ftpWatts)))
    override val state: StateFlow<FreeRideState> = mutableState.asStateFlow()

    override suspend fun run() = trainer.driveRide(timeSource, ::tick)

    override fun pause() = mutableState.update { it.copy(clock = it.clock.copy(isPaused = true)) }

    override fun resume() = mutableState.update { it.copy(clock = it.clock.copy(isPaused = false)) }

    fun select(mode: FreeRideMode) = mutableState.update { it.copy(mode = mode) }

    /** Moves the grade or the target watts, whichever is in use, by [steps]. */
    fun adjust(steps: Int) = mutableState.update {
        when (it.mode) {
            FreeRideMode.GRADE ->
                it.copy(chosenGradePercent = (it.chosenGradePercent + steps).coerceIn(GRADE_RANGE_PERCENT))
            FreeRideMode.POWER -> it.copy(targetWatts = (it.targetWatts + steps * WATT_STEP).coerceIn(WATT_RANGE))
        }
    }

    private fun tick(elapsed: Duration, linkReady: Boolean): Boolean {
        val telemetry = trainer.telemetry.value
        val capabilities = trainer.capabilities.value
        val next = mutableState.updateAndGet { it.inUsableMode(capabilities).advance(elapsed, linkReady, telemetry) }
        trainer.apply(next.load)
        return next.isFinished
    }

    /** A trainer that can only do one of the two keeps the ride in that one. */
    private fun FreeRideState.inUsableMode(capabilities: TrainerCapabilities) = when {
        !capabilities.targetPower -> copy(mode = FreeRideMode.GRADE)
        !capabilities.roadGrade -> copy(mode = FreeRideMode.POWER)
        else -> this
    }

    private fun FreeRideState.advance(elapsed: Duration, linkReady: Boolean, telemetry: TrainerTelemetry): FreeRideState {
        val nextClock = clock.advance(elapsed, linkReady, telemetry.isPedaling)
        val road = gradePercent ?: 0.0
        val nextSpeed = if (nextClock.isHalted) {
            0.0
        } else {
            bike.nextSpeed(metersPerSecond, telemetry.powerWatts ?: 0, road, elapsed)
        }
        val target = when {
            nextClock.isHalted -> TrainerLoad.Free
            mode == FreeRideMode.GRADE -> gradeSettings.loadFor(road)
            else -> TrainerLoad.TargetPower(targetWatts)
        }
        return copy(
            clock = nextClock,
            loadState = loadController.next(loadState, target, linkReady, telemetry, elapsed),
            distanceMeters = distanceMeters + nextSpeed * elapsed.toDouble(DurationUnit.SECONDS),
            metersPerSecond = nextSpeed,
        )
    }

    companion object {
        /** Stored as the ride's title, like the names of built-in workouts, and translated when shown. */
        const val TITLE = "Free ride"

        val GRADE_RANGE_PERCENT = -10..20
        val WATT_RANGE = 50..1000
        const val WATT_STEP = 10

        /** Half of FTP, in whole steps. */
        private fun easyWatts(ftpWatts: Int) =
            ((ftpWatts / 2.0 / WATT_STEP).roundToInt() * WATT_STEP).coerceIn(WATT_RANGE)
    }
}
