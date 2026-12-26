package io.github.tobiwan88.velopace.training

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import java.time.LocalDate
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Today, and again when another day begins or the clock is set. Every new collector reads it anew, so a
 * return from the background does not stay on yesterday.
 */
fun Context.observeCurrentDay(now: () -> LocalDate = LocalDate::now): Flow<LocalDate> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(now())
        }
    }
    val changes = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }
    registerReceiver(receiver, changes)
    // Read after registering, so that a midnight in between is not missed.
    trySend(now())
    awaitClose { unregisterReceiver(receiver) }
}.distinctUntilChanged()
