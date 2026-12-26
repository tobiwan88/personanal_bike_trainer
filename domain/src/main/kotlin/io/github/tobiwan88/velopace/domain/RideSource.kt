package io.github.tobiwan88.velopace.domain

import java.time.LocalDate

class SourceRide(val id: String, val startedAtMs: Long, val fit: ByteArray)

interface RideSource {
    /** Streams one ride at a time and returns the count of unreadable originals. */
    suspend fun fetch(accept: suspend (SourceRide) -> Unit): Int
    fun hints(today: LocalDate): HealthData? = null
}

class InvalidKey : Exception()
class RateLimited(val untilMs: Long) : Exception()
class InvalidResponse : Exception()
