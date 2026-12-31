package io.github.tobiwan88.velopace.domain

import kotlin.math.abs

/** Positive when watts per heartbeat decreased in the second half of a steady effort. */
data class AerobicDecoupling(val minutes: Int, val firstRatio: Double, val secondRatio: Double) {
    val percent: Double get() = 100 * (1 - secondRatio / firstRatio)
}

private const val SAMPLES_PER_MINUTE = 60
private const val WARM_UP = 5 * SAMPLES_PER_MINUTE
private const val MIN_MINUTES = 20
private const val MAX_MINUTE_VARIATION = 0.15
private const val MAX_POWER_CHANGE = 0.05

/**
 * One sample per second. Skip the first five minutes and use the longest qualifying continuous
 * endurance block. These cutoffs are selection heuristics, not an assessment of the rider.
 */
fun aerobicDecoupling(samples: List<RideSample>, ftpWatts: Int): AerobicDecoupling? {
    if (samples.size < WARM_UP + MIN_MINUTES * SAMPLES_PER_MINUTE) return null
    val steady = mutableListOf<Minute>()
    var best: AerobicDecoupling? = null
    var start = WARM_UP

    fun finish() {
        if (steady.size > (best?.minutes ?: 0)) steady.comparison()?.let { best = it }
        steady.clear()
    }

    for (index in WARM_UP until samples.size) {
        val sample = samples[index]
        val gap = sample.recordedAtMs - samples[index - 1].recordedAtMs
        val missing = (sample.powerWatts ?: 0) <= 0 || (sample.heartRateBpm ?: 0) <= 0
        if (missing || gap !in 1L..1500L) {
            finish()
            start = if (missing) index + 1 else index
        }
        if (index - start + 1 < SAMPLES_PER_MINUTE) continue
        val minute = steadyMinute(samples.subList(start, index + 1), ftpWatts)
        start = index + 1
        val reference = steady.firstOrNull()
        if (minute == null || reference != null && abs(minute.watts / reference.watts - 1) > MAX_POWER_CHANGE) finish()
        if (minute != null) steady.add(minute)
    }
    finish()
    return best
}

private data class Minute(val watts: Double, val bpm: Double)

private fun steadyMinute(samples: List<RideSample>, ftpWatts: Int): Minute? {
    val watts = samples.sumOf { (it.powerWatts ?: 0).toDouble() } / samples.size
    if (watts / ftpWatts !in 0.45..0.85) return null
    val variance = samples.sumOf {
        val delta = (it.powerWatts ?: 0) - watts
        delta * delta
    } / samples.size
    if (variance > watts * watts * MAX_MINUTE_VARIATION * MAX_MINUTE_VARIATION) return null
    val bpm = samples.sumOf { (it.heartRateBpm ?: 0).toDouble() } / samples.size
    return Minute(watts, bpm)
}

private fun List<Minute>.comparison(): AerobicDecoupling? {
    if (size < MIN_MINUTES) return null
    val half = size / 2
    val first = subList(0, half)
    val second = subList(half, 2 * half)
    val firstPower = first.sumOf { it.watts }
    val secondPower = second.sumOf { it.watts }
    if (abs(secondPower / firstPower - 1) > MAX_POWER_CHANGE) return null
    return AerobicDecoupling(2 * half, firstPower / first.sumOf { it.bpm }, secondPower / second.sumOf { it.bpm })
}
