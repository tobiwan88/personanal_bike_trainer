package io.github.tobiwan88.velopace.power

import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.RemoteTrainer
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

private fun measurement(watts: Int, revolutions: Int, eventTime: Int) = bytes(
    0x20, 0x00, watts, watts shr 8, revolutions, revolutions shr 8, eventTime, eventTime shr 8,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PowerTrainerTest {
    @Test
    fun `power and crank data are found behind the other fields`() {
        val packet = bytes(
            0x35, 0x00, // balance, torque, wheel and crank data
            0xC8, 0x00,
            0x64,
            0x01, 0x00,
            0x01, 0x00, 0x00, 0x00, 0x02, 0x00,
            0x0A, 0x00, 0x00, 0x04,
        )

        assertEquals(CyclingPowerMeasurement(200, CrankData(10, 1024)), CyclingPowerMeasurement.parse(packet))
    }

    @Test
    fun `power alone, negative power and truncated packets`() {
        assertEquals(CyclingPowerMeasurement(150, null), CyclingPowerMeasurement.parse(bytes(0, 0, 150, 0)))
        assertEquals(CyclingPowerMeasurement(0, null), CyclingPowerMeasurement.parse(bytes(0, 0, 0xFF, 0xFF)))
        assertNull(CyclingPowerMeasurement.parse(bytes(0x20, 0x00, 150, 0, 1)))
        assertNull(CyclingPowerMeasurement.parse(bytes(0)))
    }

    @Test
    fun `cadence follows the crank count across its wrap and drops to zero when it stops`() = runTest {
        val cadence = CrankCadence(testTimeSource)

        assertNull(cadence.next(CrankData(65_535, 65_000)))
        assertEquals(90.0, cadence.next(CrankData(0, 147))!!, 0.2)
        advanceTimeBy(1.seconds)
        assertEquals(90.0, cadence.next(CrankData(0, 147))!!, 0.2)
        advanceTimeBy(3.seconds)
        assertEquals(0.0, cadence.next(CrankData(0, 147)))
        // The event time has wrapped unseen, so this turn says nothing about speed.
        assertEquals(0.0, cadence.next(CrankData(1, 200)))
        assertEquals(60.0, cadence.next(CrankData(2, 1224))!!)
    }

    @Test
    fun `a power-only trainer is ready, measures and takes no load`() = runTest {
        val sensor = FakeSensor()
        val trainer = connect(sensor)

        trainer.apply(TrainerLoad.TargetPower(300))
        advanceTimeBy(3.seconds)

        assertTrue(trainer.capabilities.value.isDisplayOnly)
        assertEquals(180, trainer.telemetry.value.powerWatts)
        assertEquals(60.0, trainer.telemetry.value.cadenceRpm)
    }

    @Test
    fun `a sensor that stays quiet is connected and standing still`() = runTest {
        val sensor = FakeSensor().apply { isQuiet = true }

        val trainer = connect(sensor)

        assertEquals(TrainerTelemetry(), trainer.telemetry.value)
    }

    @Test
    fun `silence means standstill and a lost link is reconnected`() = runTest {
        val sensor = FakeSensor()
        val trainer = connect(sensor)

        sensor.isQuiet = true
        advanceTimeBy(6.seconds)
        assertEquals(TrainerTelemetry(powerWatts = 0, cadenceRpm = 0.0), trainer.telemetry.value)

        sensor.isReachable = false
        advanceTimeBy(2.seconds)
        assertEquals(TrainerLink.LOST, trainer.link.value)
        sensor.isReachable = true
        sensor.isQuiet = false
        advanceTimeBy(15.seconds)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    private fun TestScope.connect(sensor: FakeSensor): RemoteTrainer {
        val trainer = RemoteTrainer({ PowerSession(sensor.connect(), testTimeSource) })
        backgroundScope.launch { trainer.stayConnected() }
        advanceTimeBy(3.5.seconds)
        assertEquals(TrainerLink.READY, trainer.link.value)
        return trainer
    }
}

/** One measurement a second at 60 rpm and 180 W. */
private class FakeSensor {
    var isReachable = true
    var isQuiet = false
    private var turns = 0

    fun connect(): PowerConnection {
        if (!isReachable) throw IOException("Out of reach")
        return object : PowerConnection {
            override val measurements: Flow<ByteArray> = flow {
                while (true) {
                    delay(1.seconds)
                    if (!isReachable) throw IOException("Link lost")
                    if (isQuiet) continue
                    turns++
                    emit(measurement(180, turns, turns * 1024))
                }
            }

            override fun close() = Unit
        }
    }
}
