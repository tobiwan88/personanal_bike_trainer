package io.github.tobiwan88.biketrainer.ui.ride

import io.github.tobiwan88.biketrainer.workout.FreeRideMode

class RideActions(val pause: () -> Unit, val resume: () -> Unit, val end: () -> Unit)

class WorkoutActions(
    val skipStep: () -> Unit,
    val adjustIntensity: (deltaPercent: Int) -> Unit,
    val setErg: (isOn: Boolean) -> Unit,
)

class FreeRideActions(val select: (FreeRideMode) -> Unit, val adjust: (steps: Int) -> Unit)
