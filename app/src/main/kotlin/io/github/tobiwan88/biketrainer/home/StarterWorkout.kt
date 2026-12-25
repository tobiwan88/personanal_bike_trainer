package io.github.tobiwan88.biketrainer.home

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.time.Duration.Companion.minutes

val starterWorkout = Workout(
    name = "Easy intervals",
    steps = listOf(
        WorkoutStep(5.minutes, StepTarget.FtpPercent(40.0, 65.0)),
        WorkoutStep(4.minutes, StepTarget.FtpPercent(80.0)),
        WorkoutStep(2.minutes, StepTarget.FtpPercent(50.0)),
        WorkoutStep(4.minutes, StepTarget.FtpPercent(80.0)),
        WorkoutStep(5.minutes, StepTarget.FreeRide),
    ),
)
