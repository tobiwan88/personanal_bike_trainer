package io.github.tobiwan88.biketrainer.ride

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.PowerManager
import io.github.tobiwan88.biketrainer.BikeTrainerApplication
import io.github.tobiwan88.biketrainer.MainActivity
import io.github.tobiwan88.biketrainer.R
import io.github.tobiwan88.biketrainer.ui.R as UiR
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the process alive during a ride and offers its controls as a notification. */
class RideService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller get() = (application as BikeTrainerApplication).rideController
    private val notifications get() = getSystemService(NotificationManager::class.java)
    private lateinit var wakeLock: PowerManager.WakeLock

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, getString(R.string.ride_channel), NotificationManager.IMPORTANCE_LOW)
        notifications.createNotificationChannel(channel)
        startForeground(NOTIFICATION_ID, notification(false), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bike-trainer:ride")
        wakeLock.acquire(LONGEST_RIDE.inWholeMilliseconds)
        scope.launch { followActiveRide() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> controller.active.value?.ride?.pause()
            ACTION_RESUME -> controller.active.value?.ride?.resume()
            ACTION_STOP -> controller.stop()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun followActiveRide() {
        controller.active
            .flatMapLatest { it?.ride?.state?.map { state -> state.clock.isPaused } ?: flowOf(null) }
            .distinctUntilChanged()
            .collect { isPaused ->
                if (isPaused == null) stopSelf() else notifications.notify(NOTIFICATION_ID, notification(isPaused))
            }
    }

    private fun notification(isPaused: Boolean): Notification {
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val toggle = if (isPaused) action(ACTION_RESUME, UiR.string.resume) else action(ACTION_PAUSE, UiR.string.pause)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(if (isPaused) R.string.ride_paused else R.string.ride_running))
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(toggle)
            .addAction(action(ACTION_STOP, UiR.string.end_ride))
            .build()
    }

    private fun action(name: String, label: Int): Notification.Action {
        val intent = Intent(this, RideService::class.java).setAction(name)
        val pendingIntent = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null as Icon?, getString(label), pendingIntent).build()
    }

    private companion object {
        const val CHANNEL = "ride"
        const val NOTIFICATION_ID = 1
        const val ACTION_PAUSE = "pause"
        const val ACTION_RESUME = "resume"
        const val ACTION_STOP = "stop"
        val LONGEST_RIDE = 12.hours
    }
}
