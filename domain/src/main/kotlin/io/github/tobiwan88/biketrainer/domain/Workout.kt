package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration

data class Workout(val name: String, val steps: List<WorkoutStep>) {
    init {
        require(steps.isNotEmpty()) { "A workout needs at least one step" }
    }

    val stepEnds: List<Duration> = steps.runningFold(Duration.ZERO) { end, step -> end + step.duration }.drop(1)
    val duration: Duration get() = stepEnds.last()
}

data class WorkoutStep(val duration: Duration, val target: StepTarget) {
    init {
        require(duration.isPositive()) { "A workout step needs a positive duration" }
    }
}

sealed interface StepTarget {
    data object FreeRide : StepTarget
    data class FtpPercent(val start: Double, val end: Double = start) : StepTarget
}
