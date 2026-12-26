package io.github.tobiwan88.velopace.domain

import java.time.LocalDate
import kotlin.time.Duration

/** A ride a [RideSource] offers. [startedAtMs] is null if the source cannot tell. */
data class SourceRide(val id: String, val startedAtMs: Long?)

/** Wanted rides that did not arrive. [capped] if the source left older rides unlooked at. */
data class FetchReport(val unreadable: Int = 0, val failed: Int = 0, val capped: Boolean = false)

/**
 * A service the rider's rides and recovery values come from.
 *
 * Threads: every call may block on the network. The app calls them on an IO thread.
 *
 * Exceptions, for whatever concerns the account or the connection: [InvalidKey] if the credentials are
 * refused, [RateLimited] if the service wants a pause, [InvalidResponse] for an answer that makes no sense,
 * and IOException if it cannot be reached. What `wants` and `accept` throw passes through. A single ride
 * that fails is not thrown, but counted in the [FetchReport].
 *
 * What the app ignores: all it keeps of a ride comes from the FIT file. [SourceRide.id] only names the ride,
 * and [SourceRide.startedAtMs] only decides whether to download it. Recovery values are never stored, and
 * count only where Health Connect has none.
 */
interface RideSource {
    /**
     * Offers each ride once to [wants], newest first, and downloads only the wanted ones. Their FIT files
     * go to [accept] one at a time.
     */
    suspend fun fetch(
        wants: suspend (SourceRide) -> Boolean,
        accept: suspend (SourceRide, ByteArray) -> Unit,
    ): FetchReport

    /** Null if not known. A failure here says nothing about the rides or the other value. */
    fun lastNightSleep(today: LocalDate): Duration? = null

    fun restingHeartRate(today: LocalDate): RestingHeartRate? = null
}

class InvalidKey : Exception()
class RateLimited(val untilMs: Long) : Exception()
class InvalidResponse : Exception()
