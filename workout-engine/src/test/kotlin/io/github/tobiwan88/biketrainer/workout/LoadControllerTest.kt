package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

class LoadControllerTest {
    private val controller = LoadController()

    @Test
    fun `large power jump ramps linearly and then holds`() {
        val loads = generateSequence(step(LoadState.PowerHold(100), targetWatts = 250)) { step(it, targetWatts = 250) }
            .take(5)
            .toList()

        assertEquals(listOf(100, 150, 200, 250, 250), loads.map { (it.load as TrainerLoad.TargetPower).watts })
        assertEquals(LoadState.PowerHold(250), loads.last())
    }

    @Test
    fun `ramp duration stays between two and four seconds`() {
        assertEquals(2.seconds, assertIs<LoadState.PowerRamp>(step(LoadState.PowerHold(100), 130)).duration)
        assertEquals(4.seconds, assertIs<LoadState.PowerRamp>(step(LoadState.PowerHold(100), 900)).duration)
    }

    @Test
    fun `small power change applies immediately`() {
        assertEquals(LoadState.PowerHold(210), step(LoadState.PowerHold(200), targetWatts = 210))
    }

    @Test
    fun `ramp follows a slowly moving target without restarting`() {
        val ramp = LoadState.PowerRamp(fromWatts = 100, toWatts = 200, duration = 2.seconds)

        assertEquals(ramp.copy(toWatts = 202, elapsed = 1.seconds), step(ramp, targetWatts = 202))
    }

    @Test
    fun `cadence drop releases resistance during hold and ramp`() {
        val ramp = LoadState.PowerRamp(fromWatts = 100, toWatts = 250, duration = 3.seconds)

        listOf(LoadState.PowerHold(250), ramp).forEach {
            assertEquals(TrainerLoad.Free, step(it, targetWatts = 250, cadence = 44.0).load)
        }
    }

    @Test
    fun `resistance returns by ramp only after sustained cadence recovery`() {
        val hesitating = step(LoadState.CadenceProtection(), 250, cadence = 50.0)
        val recovering = step(hesitating, 250, cadence = 80.0, power = 120)
        val recovered = step(recovering, 250, cadence = 80.0, power = 120)

        assertEquals(LoadState.CadenceProtection(), hesitating)
        assertEquals(LoadState.CadenceProtection(1.seconds), recovering)
        assertEquals(120, assertIs<LoadState.PowerRamp>(recovered).fromWatts)
    }

    @Test
    fun `lost link releases and reconnect ramps from current power`() {
        val lost = step(LoadState.PowerHold(250), 250, linkReady = false)
        val reconnected = step(lost, 250, power = 100)

        assertEquals(LoadState.LinkLost, lost)
        assertEquals(TrainerLoad.TargetPower(100), reconnected.load)
    }

    private fun step(
        state: LoadState,
        targetWatts: Int,
        cadence: Double = 90.0,
        power: Int = 0,
        linkReady: Boolean = true,
    ) = controller.next(
        state = state,
        target = TrainerLoad.TargetPower(targetWatts),
        linkReady = linkReady,
        telemetry = TrainerTelemetry(powerWatts = power, cadenceRpm = cadence),
        elapsed = 1.seconds,
    )
}
