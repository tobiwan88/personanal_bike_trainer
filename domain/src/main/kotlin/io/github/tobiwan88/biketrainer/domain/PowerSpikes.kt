package io.github.tobiwan88.biketrainer.domain

/**
 * The power of each sample, 0 without one. A jump of a second or two far above the samples around it
 * is a measuring fault, common with outdoor power meters, and takes their value.
 */
fun List<RideSample>.powerWithoutSpikes(): IntArray {
    val power = IntArray(size) { this[it].powerWatts ?: 0 }
    return IntArray(size) { index ->
        // Spares sorting for all the samples that are too low to be a spike.
        if (power[index] <= SPIKE_WATTS) return@IntArray power[index]
        val around = power.copyOfRange(maxOf(0, index - REACH), minOf(size, index + REACH + 1))
        around.sort()
        val usual = around[(around.size - 1) / 2]
        if (power[index] > SPIKE_FACTOR * usual && power[index] - usual > SPIKE_WATTS) usual else power[index]
    }
}

private const val REACH = 2
private const val SPIKE_FACTOR = 2
private const val SPIKE_WATTS = 300
