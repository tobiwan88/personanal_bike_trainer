package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

private const val REQUEST_CONTROL = 0x00
private const val SET_TARGET_POWER = 0x05
private const val START = 0x07
private const val SIMULATION = 0x11

private const val NOT_SUPPORTED = 0x02
private const val INVALID_PARAMETER = 0x03
private const val FAILED = 0x04
private const val NOT_PERMITTED = 0x05

private val FLAT_ROAD = listOf(SIMULATION, 0, 0, 0, 0, 40, 51)
private fun power(watts: Int) = listOf(SET_TARGET_POWER, watts and 0xFF, watts shr 8)

@OptIn(ExperimentalCoroutinesApi::class)
class FtmsTrainerTest {
    private val trainer = ScriptedTrainer()
    private val ride = FtmsTrainer(trainer)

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
    fun `a garbled answer takes no ability away`() = runTest {
        connect()
        trainer.garbled = true

        apply(TrainerLoad.TargetPower(200))

        assertEquals(TrainerLink.LOST, ride.link.value)
        assertEquals(TrainerCapabilities(), ride.capabilities.value)
    }

    private fun TestScope.connect(): Job {
        val job = backgroundScope.launch { ride.stayConnected() }
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLink.READY, ride.link.value)
        return job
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
    private val refusals = mutableMapOf<Int, Pair<Int, (List<Int>) -> Boolean>>()

    fun refuse(opcode: Int, result: Int, only: (List<Int>) -> Boolean = { true }) {
        refusals[opcode] = result to only
    }

    override suspend fun connect(): FtmsConnection {
        connections++
        return Connection()
    }

    private inner class Connection : FtmsConnection {
        override val indoorBikeData: Flow<ByteArray> = flow {
            while (true) {
                delay(250.milliseconds)
                // Power only: speed absent, instantaneous power 150 W.
                emit(byteArrayOf(0x41, 0x00, 0x96.toByte(), 0x00))
            }
        }

        override suspend fun readSupportedPowerRange() = byteArrayOf(30, 0, 0xD0.toByte(), 0x07, 1, 0)

        override suspend fun requestControlPoint(request: ByteArray): ByteArray {
            val bytes = request.map { it.toInt() and 0xFF }
            requests += bytes
            if (garbled) return byteArrayOf(0x80.toByte())
            val refusal = refusals[bytes.first()]?.takeIf { (_, applies) -> applies(bytes) }
            return byteArrayOf(0x80.toByte(), request[0], (refusal?.first ?: 0x01).toByte())
        }

        override fun close() = Unit
    }
}
