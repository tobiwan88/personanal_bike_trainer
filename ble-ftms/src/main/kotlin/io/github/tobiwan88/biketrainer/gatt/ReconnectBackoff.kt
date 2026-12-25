package io.github.tobiwan88.biketrainer.gatt

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class ReconnectBackoff(val initial: Duration = 1.seconds, val maximum: Duration = 8.seconds) {
    fun after(previous: Duration?): Duration = previous?.let { (it * 2).coerceAtMost(maximum) } ?: initial
}
