package io.github.tobiwan88.biketrainer.ride

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.heartrate.HeartRateStrap
import io.github.tobiwan88.biketrainer.storage.session.SessionDao
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.session.record
import io.github.tobiwan88.biketrainer.storage.session.toEntity
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import io.github.tobiwan88.biketrainer.workout.intervalCues
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActiveRide(
    val ride: Ride,
    val trainer: Trainer,
    val strap: HeartRateStrap?,
    val hasIntervalSounds: Boolean,
    val hasOnlineMap: Boolean,
) {
    val telemetry: Flow<TrainerTelemetry> =
        combine(trainer.telemetry, strap?.heartRateBpm ?: flowOf(null), ::preferStrapHeartRate)

    fun sample(recordedAtMs: Long): RideSample {
        val telemetry = preferStrapHeartRate(trainer.telemetry.value, strap?.heartRateBpm?.value)
        val state = ride.state.value
        return RideSample(
            recordedAtMs = recordedAtMs,
            powerWatts = telemetry.powerWatts,
            targetPowerWatts = (state.load as? TrainerLoad.TargetPower)?.watts,
            cadenceRpm = telemetry.cadenceRpm,
            heartRateBpm = telemetry.heartRateBpm,
            speedKph = state.speedKph ?: telemetry.speedKph,
            distanceMeters = state.distanceMeters,
            gradePercent = state.gradePercent,
        )
    }

    private fun preferStrapHeartRate(telemetry: TrainerTelemetry, strapBpm: Int?) =
        telemetry.copy(heartRateBpm = strapBpm ?: telemetry.heartRateBpm)
}

class RideController(
    private val context: Context,
    private val sessions: SessionDao,
    private val scope: CoroutineScope,
) {
    private val mutableActive = MutableStateFlow<ActiveRide?>(null)
    val active: StateFlow<ActiveRide?> = mutableActive.asStateFlow()

    private val mutableFinishedSessions = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val finishedSessions: SharedFlow<Long> = mutableFinishedSessions.asSharedFlow()

    private val intervalSounds = IntervalSounds(context)

    private var rideJob: Job = scope.launch { sessions.closeOpenSessions() }

    fun start(activeRide: ActiveRide, session: SessionEntity) {
        val previousJob = rideJob
        rideJob = scope.launch {
            previousJob.cancelAndJoin()
            val sessionId = sessions.insert(session)
            mutableActive.value = activeRide
            startServiceIfPermitted()
            try {
                rideAndRecord(activeRide, sessionId)
            } finally {
                withContext(NonCancellable) {
                    sessions.closeOpenSessions()
                    if (session.ftpTest == null) saveOutcome(activeRide.ride, sessionId)
                }
                mutableFinishedSessions.tryEmit(sessionId)
                mutableActive.value = null
            }
        }
    }

    fun stop() = rideJob.cancel()

    private suspend fun saveOutcome(ride: Ride, sessionId: Long) {
        val outcome = (ride as? WorkoutRide)?.state?.value?.outcome ?: return
        if (outcome.hardPlanned.isPositive()) sessions.saveOutcome(outcome.toEntity(sessionId))
    }

    private suspend fun rideAndRecord(activeRide: ActiveRide, sessionId: Long) = coroutineScope {
        launch { activeRide.trainer.stayConnected() }
        launch { activeRide.strap?.stayConnected() }
        launch { recordEverySecond(activeRide, sessionId) }
        val announcing = launch { announceIntervals(activeRide) }
        activeRide.ride.run()
        announcing.join()
        coroutineContext.cancelChildren()
    }

    private suspend fun announceIntervals(activeRide: ActiveRide) {
        val ride = activeRide.ride as? WorkoutRide ?: return
        if (!activeRide.hasIntervalSounds) return
        val playback = ride.state.transformWhile {
            emit(it.playback)
            !it.isFinished
        }
        intervalSounds.play(playback.intervalCues())
    }

    private suspend fun recordEverySecond(activeRide: ActiveRide, sessionId: Long) {
        while (true) {
            delay(1.seconds)
            val state = activeRide.ride.state.value
            // A finished ride stays on screen until its last beep has sounded.
            val isRiding = activeRide.trainer.link.value == TrainerLink.READY && !state.clock.isHalted && !state.isFinished
            if (isRiding) sessions.record(sessionId, activeRide.sample(System.currentTimeMillis()))
        }
    }

    /** A connected-device service requires the Bluetooth permission, which a simulated ride may not have. */
    private fun startServiceIfPermitted() {
        if (context.checkSelfPermission(BLUETOOTH_CONNECT) == PERMISSION_GRANTED) {
            context.startForegroundService(Intent(context, RideService::class.java))
        }
    }
}
