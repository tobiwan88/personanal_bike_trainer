package io.github.tobiwan88.biketrainer.ride

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.heartrate.HeartRateStrap
import io.github.tobiwan88.biketrainer.storage.session.SessionDao
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.session.record
import io.github.tobiwan88.biketrainer.storage.session.toEntity
import io.github.tobiwan88.biketrainer.workout.ComfortCoach
import io.github.tobiwan88.biketrainer.workout.ComfortNotice
import io.github.tobiwan88.biketrainer.workout.IntervalCue
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import io.github.tobiwan88.biketrainer.workout.intervalCues
import io.github.tobiwan88.biketrainer.workout.isQuietMoment
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes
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
    val settings: RiderSettings,
) {
    private val mutableNotice = MutableStateFlow<ComfortNotice?>(null)
    val notice: StateFlow<ComfortNotice?> = mutableNotice.asStateFlow()

    fun show(notice: ComfortNotice?) {
        mutableNotice.value = notice
    }

    /** Not while connecting, paused, standing still or finished. */
    val isRiding: Boolean
        get() {
            val state = ride.state.value
            return trainer.link.value == TrainerLink.READY && !state.clock.isHalted && !state.isFinished
        }

    val telemetry: Flow<TrainerTelemetry> =
        combine(trainer.telemetry, strap?.heartRateBpm ?: flowOf(null), ::preferStrapHeartRate)

    fun sample(recordedAtMs: Long): RideSample {
        val telemetry = latestTelemetry()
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

    fun latestTelemetry(): TrainerTelemetry =
        preferStrapHeartRate(trainer.telemetry.value, strap?.heartRateBpm?.value)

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
        launch { lookAfterRider(activeRide) }
        val announcing = launch { announceIntervals(activeRide) }
        activeRide.ride.run()
        announcing.join()
        coroutineContext.cancelChildren()
    }

    private suspend fun announceIntervals(activeRide: ActiveRide) {
        val ride = activeRide.ride as? WorkoutRide ?: return
        if (!activeRide.settings.intervalSounds) return
        val playback = ride.state.transformWhile {
            emit(it.playback)
            !it.isFinished
        }
        intervalSounds.play(playback.intervalCues())
    }

    private suspend fun recordEverySecond(activeRide: ActiveRide, sessionId: Long) {
        while (true) {
            delay(1.seconds)
            // A finished ride stays on screen until its last beep has sounded.
            if (activeRide.isRiding) sessions.record(sessionId, activeRide.sample(System.currentTimeMillis()))
        }
    }

    private suspend fun lookAfterRider(activeRide: ActiveRide) = coroutineScope {
        val settings = activeRide.settings
        val coach = ComfortCoach(
            drinkEvery = settings.drinkReminderMinutes.takeIf { it > 0 }?.minutes,
            remindOfFan = settings.fanReminder,
            maxHeartRateBpm = settings.maxHeartRate(LocalDate.now().year),
        )
        while (true) {
            delay(1.seconds)
            if (!activeRide.isRiding) {
                coach.interrupt()
                continue
            }
            val playback = (activeRide.ride as? WorkoutRide)?.state?.value?.playback
            val notice = coach.nextSecond(
                activeRide.ride.state.value.clock.ridden,
                activeRide.latestTelemetry().heartRateBpm,
                playback?.isQuietMoment ?: true,
            )
            if (notice != null && notice != activeRide.notice.value && settings.reminderSounds) {
                launch { intervalSounds.play(flowOf(IntervalCue.NOTICE)) }
            }
            activeRide.show(notice)
        }
    }

    /** A connected-device service requires the Bluetooth permission, which a simulated ride may not have. */
    private fun startServiceIfPermitted() {
        if (context.checkSelfPermission(BLUETOOTH_CONNECT) == PERMISSION_GRANTED) {
            context.startForegroundService(Intent(context, RideService::class.java))
        }
    }
}
