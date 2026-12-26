package io.github.tobiwan88.velopace.health

import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The latest of what Health Connect says, and the rider's switch for it. */
class HealthHints(private val healthConnect: HealthConnect, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(healthConnect.current())
    val state: StateFlow<HealthState> = mutableState.asStateFlow()
    private var reading: Job? = null

    /** Only called with the app in front: Health Connect refuses to be read from the background. */
    fun refresh() {
        reading?.cancel()
        reading = scope.launch { mutableState.value = healthConnect.read() }
    }

    /**
     * Reads now and again on every new day, for as long as this is collected, as what was read belongs to
     * the day it was read on.
     */
    suspend fun keepCurrent(days: Flow<LocalDate>) = days.collect { refresh() }

    fun turnOff() {
        healthConnect.isOn = false
        refresh()
    }

    /** After the rider answered the request: it is on if anything is allowed, which is returned. */
    suspend fun turnOnIfAllowed(): Boolean {
        healthConnect.isOn = healthConnect.allowed().isNotEmpty()
        refresh()
        return healthConnect.isOn
    }
}
