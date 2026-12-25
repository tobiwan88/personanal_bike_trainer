package io.github.tobiwan88.biketrainer.ui.ride

class RideActions(val pause: () -> Unit, val resume: () -> Unit, val end: () -> Unit)

class WorkoutActions(val skipStep: () -> Unit, val adjustIntensity: (deltaPercent: Int) -> Unit)
