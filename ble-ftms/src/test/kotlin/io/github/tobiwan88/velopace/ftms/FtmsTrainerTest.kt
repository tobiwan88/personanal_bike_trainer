package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.trainer.RemoteTrainer
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

private const val REQUEST_CONTROL = 0x00
private const val SET_TARGET_POWER = 0x05
private const val START = 0x07
private const val SIMULATION = 0x11

private const val NOT_SUPPORTED = 0x02
private const val INVALID_PARAMETER = 0x03
private const val FAILED = 0x04
private const val NOT_PERMITTED = 0x05

private val FLAT_ROAD = listOf(SIMULATION, 0, 0, 0, 0, 40, 51)
private fun grade(percent: Double) = ControlPoint.setLoad(TrainerLoad.RoadGrade(percent)).map { it.toInt() and 0xFF }
private fun power(watts: Int) = listOf(SET_TARGET_POWER, watts and 0xFF, watts shr 8)

@OptIn(ExperimentalCoroutinesApi::class)
class FtmsTrainerTest {
    private val trainer = ScriptedTrainer()
    private val ride = FtmsTrainer(trainer)

    @Test
    fun `split packets keep recent power but ongoing cadence cannot prolong missing power`() = runTest {
        val remote = RemoteTrainer({ FtmsSession(trainer.connect()) }, timeSource = testTimeSource)
        backgroundScope.launch { remote.stayConnected() }
        advanceTimeBy(1.seconds)
        trainer.onlyCadence = true
        advanceTimeBy(2.seconds)
        assertEquals(150, remote.telemetry.value.powerWatts)
        assertEquals(85.0, remote.telemetry.value.cadenceRpm)
        advanceTimeBy(3.seconds)
        assertEquals(null, remote.telemetry.value.powerWatts)
        assertEquals(85.0, remote.telemetry.value.cadenceRpm)
        assertEquals(TrainerLink.READY, remote.link.value)
        trainer.onlyCadence = false
        advanceTimeBy(1.seconds)
        assertEquals(150, remote.telemetry.value.powerWatts)
        assertEquals(85.0, remote.telemetry.value.cadenceRpm)
        advanceTimeBy(4.seconds)
        assertEquals(null, remote.telemetry.value.cadenceRpm)
        assertEquals(150, remote.telemetry.value.powerWatts)
    }

    @Test
    fun `a trainer that refuses to start is ridden all the same`() = runTest {
        trainer.refuse(START, FAILED)

        connect()
        apply(TrainerLoad.TargetPower(200))

        assertEquals(1, trainer.connections)
        assertEquals(power(200), trainer.requests.last())
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `a failure nobody expected releases the resistance on its way out`() = runTest {
        val connection = backgroundScope.async { runCatching { ride.stayConnected() } }
        advanceTimeBy(1.seconds)
        apply(TrainerLoad.TargetPower(200))

        trainer.isBroken = true
        advanceTimeBy(1.seconds)

        assertIs<IllegalStateException>(connection.await().exceptionOrNull())
        assertEquals(FLAT_ROAD, trainer.requests.last())
    }

    @Test
    fun `without simulation mode ERG works and the lightest target releases`() = runTest {
        trainer.refuse(SIMULATION, NOT_SUPPORTED)

        connect()
        assertEquals(TrainerCapabilities(roadGrade = false), ride.capabilities.value)
        assertEquals(power(30), trainer.requests.last())

        apply(TrainerLoad.TargetPower(220))
        assertEquals(power(220), trainer.requests.last())
        apply(TrainerLoad.RoadGrade(6.0))
        assertEquals(power(30), trainer.requests.last())
        assertEquals(1, trainer.connections)
    }

    @Test
    fun `the release before disconnecting uses the lightest target without simulation mode`() = runTest {
        trainer.refuse(SIMULATION, NOT_SUPPORTED)
        val connection = connect()
        apply(TrainerLoad.TargetPower(220))

        connection.cancelAndJoin()

        assertEquals(power(30), trainer.requests.last())
    }

    @Test
    fun `a trainer that takes no load is shown for what it measures`() = runTest {
        trainer.refuse(SIMULATION, NOT_SUPPORTED)
        trainer.refuse(SET_TARGET_POWER, NOT_SUPPORTED)

        connect()
        val asked = trainer.requests.size
        apply(TrainerLoad.TargetPower(220))
        apply(TrainerLoad.RoadGrade(6.0))

        assertEquals(TrainerCapabilities(targetPower = false, roadGrade = false), ride.capabilities.value)
        assertEquals(TrainerLink.READY, ride.link.value)
        assertEquals(asked, trainer.requests.size)
        assertEquals(1, trainer.connections)
    }

    @Test
    fun `a refused grade releases the resistance without reconnecting`() = runTest {
        connect()
        trainer.refuse(SIMULATION, INVALID_PARAMETER) { it != FLAT_ROAD }

        apply(TrainerLoad.RoadGrade(12.0))

        assertEquals(FLAT_ROAD, trainer.requests.last())
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
        assertEquals(1, trainer.connections)
    }

    @Test
    fun `a target the trainer does not know releases the resistance and is not asked again`() = runTest {
        connect()
        trainer.refuse(SET_TARGET_POWER, NOT_SUPPORTED)

        apply(TrainerLoad.TargetPower(200))
        apply(TrainerLoad.TargetPower(210))

        assertEquals(TrainerCapabilities(targetPower = false), ride.capabilities.value)
        assertEquals(1, trainer.requests.count { it.first() == SET_TARGET_POWER })
        assertEquals(FLAT_ROAD, trainer.requests.last())
        assertEquals(1, trainer.connections)
    }

    @Test
    fun `lost control is taken again on a new connection`() = runTest {
        connect()
        trainer.refuse(SET_TARGET_POWER, NOT_PERMITTED)

        apply(TrainerLoad.TargetPower(200))
        advanceTimeBy(3.seconds)

        assertEquals(2, trainer.connections)
        assertEquals(TrainerLink.READY, ride.link.value)
        assertEquals("The target power was refused", ride.lossReason)
    }

    @Test
    fun `a release that is refused drops the connection`() = runTest {
        connect()
        trainer.refuse(SIMULATION, FAILED)

        apply(TrainerLoad.RoadGrade(5.0))

        assertEquals(TrainerLink.LOST, ride.link.value)
    }

    @Test
    fun `without control there is no ride`() = runTest {
        trainer.refuse(REQUEST_CONTROL, NOT_PERMITTED)

        backgroundScope.launch { ride.stayConnected() }
        advanceTimeBy(20.seconds)

        assertEquals(true, trainer.connections > 1)
        assertEquals(emptyList(), trainer.requests.filter { it.first() == SIMULATION })
    }

    @Test
    fun `a request left unanswered releases the load while the link is still up`() = runTest {
        connect()
        apply(TrainerLoad.TargetPower(200))
        trainer.isSilent = { it == power(220) }

        apply(TrainerLoad.TargetPower(220))
        advanceTimeBy(3.seconds)

        assertEquals(TrainerLink.LOST, ride.link.value)
        assertEquals(1, trainer.connections)
        assertEquals(FLAT_ROAD, trainer.requests.last())
    }

    @Test
    fun `stopping while a request is in flight that is never answered releases`() = runTest {
        val connection = connect()
        apply(TrainerLoad.TargetPower(200))
        trainer.isSilent = { it == power(220) }
        apply(TrainerLoad.TargetPower(220))

        connection.cancelAndJoin()

        assertEquals(FLAT_ROAD, trainer.requests.last())
    }

    @Test
    fun `a garbled answer takes no ability away`() = runTest {
        connect()
        trainer.garbled = true

        apply(TrainerLoad.TargetPower(200))

        assertEquals(TrainerLink.LOST, ride.link.value)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `a temporary refusal while connecting takes no ability away and is tried again`() = runTest {
        trainer.refuse(SIMULATION, FAILED)
        trainer.refuse(SET_TARGET_POWER, NOT_PERMITTED)

        backgroundScope.launch { ride.stayConnected() }
        advanceTimeBy(5.seconds)
        assertEquals(true, trainer.connections > 1)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)

        trainer.accept()
        advanceTimeBy(20.seconds)
        assertEquals(TrainerLink.READY, ride.link.value)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `a refused target releases and reconnects, so that the ride ramps to it again`() = runTest {
        connect()
        trainer.refuse(SET_TARGET_POWER, FAILED)

        apply(TrainerLoad.TargetPower(200))

        assertEquals(FLAT_ROAD, trainer.requests.last())
        assertEquals(TrainerLink.LOST, ride.link.value)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `stopping while the trainer is still being read releases it`() = runTest {
        trainer.readDuration = 2.seconds
        val connection = backgroundScope.launch { ride.stayConnected() }
        advanceTimeBy(1.seconds)

        connection.cancelAndJoin()

        assertEquals(FLAT_ROAD, trainer.requests.lastOrNull())
    }

    @Test
    fun `a refused steep grade is not retried with a lower one`() = runTest {
        connect()
        trainer.refuse(SIMULATION, INVALID_PARAMETER) { it != FLAT_ROAD }
        val asked = trainer.requests.size

        apply(TrainerLoad.RoadGrade(14.0))

        assertEquals(listOf(grade(14.0), FLAT_ROAD), trainer.requests.drop(asked))
    }

    @Test
    fun `a failed read neither ends nor delays the connection`() = runTest {
        trainer.failsReads = true
        trainer.refuse(SIMULATION, NOT_SUPPORTED)

        connect()

        assertEquals(1, trainer.connections)
        // Without a known range.
        assertEquals(power(25), trainer.requests.last())
    }

    @Test
    fun `a flat road refused once is asked for again`() = runTest {
        var isFirst = true
        trainer.refuse(SIMULATION, FAILED) { isFirst.also { isFirst = false } }

        connect()

        assertEquals(1, trainer.connections)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
        assertEquals(FLAT_ROAD, trainer.requests.last())
    }

    @Test
    fun `a trainer that keeps refusing simulation is ridden with target power until the next connection`() = runTest {
        trainer.refuse(SIMULATION, FAILED)

        val connection = connect()
        assertEquals(1, trainer.connections)
        assertEquals(TrainerCapabilities(roadGrade = false), ride.capabilities.value)
        assertEquals(2, trainer.requests.count { it.first() == SIMULATION })
        assertEquals(power(30), trainer.requests.last())

        trainer.accept()
        trainer.refuse(SET_TARGET_POWER, NOT_PERMITTED) { it == power(111) }
        apply(TrainerLoad.TargetPower(111))
        advanceTimeBy(3.seconds)
        assertEquals(2, trainer.connections)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)

        connection.cancelAndJoin()
        assertEquals(FLAT_ROAD, trainer.requests.last())
    }

    @Test
    fun `a target refused three times in a row stays released`() = runTest {
        connect()
        trainer.refuse(SET_TARGET_POWER, FAILED) { it == power(200) }

        repeat(3) { rampInto(200) }
        assertEquals(TrainerCapabilities(targetPower = false), ride.capabilities.value)
        assertEquals(TrainerLink.READY, ride.link.value)
        val connections = trainer.connections
        val asked = trainer.requests.size

        rampInto(200)

        assertEquals(connections, trainer.connections)
        assertEquals(emptyList(), trainer.requests.drop(asked).filter { it.first() == SET_TARGET_POWER })
    }

    @Test
    fun `an accepted grade starts the count of refused targets again`() = runTest {
        connect()
        trainer.refuse(SET_TARGET_POWER, FAILED)

        repeat(2) { rampInto(200) }
        apply(TrainerLoad.RoadGrade(3.0))
        repeat(2) { rampInto(200) }

        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `an accepted target as high as the refused one starts the count again`() = runTest {
        connect()
        var isRefusing = true
        trainer.refuse(SET_TARGET_POWER, FAILED) { isRefusing }

        repeat(2) { rampInto(200) }
        isRefusing = false
        apply(TrainerLoad.TargetPower(210))
        isRefusing = true
        repeat(2) { rampInto(200) }

        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    @Test
    fun `after a refused grade the road stays flat until the grade is near flat again`() = runTest {
        connect()
        trainer.refuse(SIMULATION, FAILED) { it == grade(8.0) }
        apply(TrainerLoad.RoadGrade(8.0))
        val asked = trainer.requests.size

        apply(TrainerLoad.RoadGrade(9.0))
        assertEquals(asked, trainer.requests.size)

        apply(TrainerLoad.RoadGrade(1.0))
        assertEquals(grade(1.0), trainer.requests.last())
        apply(TrainerLoad.RoadGrade(3.0))
        assertEquals(grade(3.0), trainer.requests.last())
        assertEquals(1, trainer.connections)
    }

    @Test
    fun `letting go of the load ends the flat road after a refused grade`() = runTest {
        connect()
        trainer.refuse(SIMULATION, FAILED) { it == grade(8.0) }
        apply(TrainerLoad.RoadGrade(8.0))

        apply(TrainerLoad.Free)
        apply(TrainerLoad.RoadGrade(5.0))

        assertEquals(grade(5.0), trainer.requests.last())
    }

    private fun TestScope.connect(): Job {
        val job = backgroundScope.launch { ride.stayConnected() }
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLink.READY, ride.link.value)
        return job
    }

    /** As a ride does after each connection: up to the target in steps. */
    private fun TestScope.rampInto(watts: Int) {
        apply(TrainerLoad.TargetPower(watts - 50))
        apply(TrainerLoad.TargetPower(watts))
        advanceTimeBy(3.seconds)
    }

    private fun TestScope.apply(load: TrainerLoad) {
        ride.apply(load)
        advanceTimeBy(100.milliseconds)
    }
}

private class ScriptedTrainer : FtmsTransport {
    val requests = mutableListOf<List<Int>>()
    var connections = 0
    var garbled = false
    var readDuration = Duration.ZERO
    var failsReads = false
    var isBroken = false
    var onlyCadence = false
    var isSilent: (List<Int>) -> Boolean = { false }
    private val refusals = mutableMapOf<Int, Pair<Int, (List<Int>) -> Boolean>>()

    fun refuse(opcode: Int, result: Int, only: (List<Int>) -> Boolean = { true }) {
        refusals[opcode] = result to only
    }

    fun accept() = refusals.clear()

    override suspend fun connect(): FtmsConnection {
        connections++
        return Connection()
    }

    private inner class Connection : FtmsConnection {
        override val indoorBikeData: Flow<ByteArray> = flow {
            while (true) {
                delay(250.milliseconds)
                check(!isBroken) { "Unexpected" }
                // Speed absent, either 85 rpm or 150 W.
                if (onlyCadence) {
                    emit(byteArrayOf(0x05, 0x00, 0xAA.toByte(), 0x00))
                } else {
                    emit(byteArrayOf(0x41, 0x00, 0x96.toByte(), 0x00))
                }
            }
        }

        override suspend fun readSupportedPowerRange(): ByteArray {
            delay(readDuration)
            if (failsReads) throw IOException("Read failed")
            return byteArrayOf(30, 0, 0xD0.toByte(), 0x07, 1, 0)
        }

        override suspend fun requestControlPoint(request: ByteArray): ByteArray {
            val bytes = request.map { it.toInt() and 0xFF }
            requests += bytes
            if (isSilent(bytes)) awaitCancellation()
            if (garbled) return byteArrayOf(0x80.toByte())
            val refusal = refusals[bytes.first()]?.takeIf { (_, applies) -> applies(bytes) }
            return byteArrayOf(0x80.toByte(), request[0], (refusal?.first ?: 0x01).toByte())
        }

        override fun close() = Unit
    }
}
