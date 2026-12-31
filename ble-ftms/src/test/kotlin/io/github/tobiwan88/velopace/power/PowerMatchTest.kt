package io.github.tobiwan88.velopace.power

import io.github.tobiwan88.velopace.domain.PowerSource
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class PowerMatchTest {
    private val bike = object : Trainer {
        override val telemetry = MutableStateFlow(TrainerTelemetry(220, 85.0))
        override val capabilities = MutableStateFlow(TrainerCapabilities())
        override val link = MutableStateFlow(TrainerLink.READY)
        var applied: TrainerLoad = TrainerLoad.Free
        override fun apply(load: TrainerLoad) {
            applied = load
        }
        override suspend fun stayConnected(): Nothing = awaitCancellation()
    }

    @Test
    fun `a meter connection failure does not interrupt the primary trainer`() = runTest {
        var attempts = 0
        val matched = PowerMatch(
            bike,
            flow {
                if (++attempts == 1) throw IOException("Sensor disconnected")
                emit(195)
                awaitCancellation()
            },
            testTimeSource,
        )
        backgroundScope.launch { matched.stayConnected() }
        runCurrent()
        assertEquals(PowerSource.FALLBACK, matched.telemetry.value.powerSource)
        assertEquals(TrainerLink.READY, matched.link.value)
        advanceTimeBy(2.seconds)
        assertEquals(2, attempts)
        assertEquals(195, matched.telemetry.value.powerWatts)
        bike.link.value = TrainerLink.LOST
        runCurrent()
        assertEquals(PowerSource.FALLBACK, matched.telemetry.value.powerSource)
    }

    @Test
    fun `external power drives bounded ERG offset and stale data falls back`() = runTest {
        val readings = MutableSharedFlow<Int>()
        val matched = PowerMatch(bike, readings, testTimeSource)
        val target = TrainerLoad.TargetPower(200)
        backgroundScope.launch { matched.stayConnected() }
        runCurrent()
        assertEquals(PowerSource.FALLBACK, matched.telemetry.value.powerSource)
        repeat(15) { second ->
            readings.emit(180)
            runCurrent()
            matched.apply(target)
            assertEquals(TrainerLoad.TargetPower(200 + minOf(20, second * 2)), bike.applied)
            advanceTimeBy(1.seconds)
        }
        assertEquals(180, matched.telemetry.value.powerWatts)
        assertEquals(PowerSource.METER, matched.telemetry.value.powerSource)
        advanceTimeBy(3.seconds)
        matched.apply(target)
        assertEquals(target, bike.applied)
        assertEquals(220, matched.telemetry.value.powerWatts)
        assertEquals(PowerSource.FALLBACK, matched.telemetry.value.powerSource)
        readings.emit(235)
        runCurrent()
        matched.apply(target)
        advanceTimeBy(1.seconds)
        matched.apply(target)
        assertEquals(TrainerLoad.TargetPower(198), bike.applied)
        bike.telemetry.value = TrainerTelemetry(200, 42.0)
        matched.apply(target)
        assertEquals(target, bike.applied)
        matched.apply(TrainerLoad.Free)
        assertEquals(TrainerLoad.Free, bike.applied)
    }
}
