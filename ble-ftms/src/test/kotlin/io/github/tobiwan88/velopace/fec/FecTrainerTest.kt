package io.github.tobiwan88.velopace.fec

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.RemoteTrainer
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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

@OptIn(ExperimentalCoroutinesApi::class)
class FecTrainerTest {
    private val tacx = FakeTacx()
    private val trainer = RemoteTrainer({ FecSession(tacx.connect(), riderWeightKg = 75.0) })

    @Test
    fun `taking over configures the rider and releases onto a flat road`() = runTest {
        connect()

        val asked = listOf(
            FecPages.basicResistanceOff(),
            FecPages.trackResistance(0.0),
            FecPages.request(FecPages.CAPABILITIES),
            FecPages.userConfiguration(75.0),
            FecPages.windResistance(),
            FecPages.trackResistance(0.0),
            FecPages.request(FecPages.COMMAND_STATUS, times = 1),
        )
        assertPages(asked, tacx.written.take(asked.size))
        assertEquals(TrainerCapabilities(isUntested = true), trainer.capabilities.value)
    }

    @Test
    fun `loads become target power and track resistance`() = runTest {
        connect()

        apply(TrainerLoad.TargetPower(250))
        assertContentEquals(FecPages.targetPower(250), tacx.written.last())
        apply(TrainerLoad.RoadGrade(6.5))
        assertContentEquals(FecPages.trackResistance(6.5), tacx.written.last())
        apply(TrainerLoad.Free)
        assertContentEquals(FecPages.trackResistance(0.0), tacx.lastCommand)
    }

    @Test
    fun `stopping releases the resistance`() = runTest {
        val connection = connect()
        apply(TrainerLoad.TargetPower(250))

        connection.cancelAndJoin()

        assertContentEquals(FecPages.trackResistance(0.0), tacx.lastCommand)
        assertTrue(tacx.isClosed)
    }

    @Test
    fun `a lost link is reconnected and starts released`() = runTest {
        connect()
        apply(TrainerLoad.TargetPower(250))

        tacx.isReachable = false
        advanceTimeBy(2.seconds)
        assertEquals(TrainerLink.LOST, trainer.link.value)
        assertEquals(TrainerTelemetry(), trainer.telemetry.value)
        apply(TrainerLoad.TargetPower(300))
        tacx.written.clear()
        tacx.isReachable = true
        advanceTimeBy(15.seconds)

        assertEquals(TrainerLink.READY, trainer.link.value)
        assertContentEquals(FecPages.trackResistance(0.0), tacx.lastCommand)
    }

    @Test
    fun `a failed write drops the connection`() = runTest {
        connect()

        tacx.failsWrites = true
        apply(TrainerLoad.TargetPower(250))

        assertEquals(TrainerLink.LOST, trainer.link.value)
    }

    @Test
    fun `telemetry joins the two data pages and survives broken ones`() = runTest {
        tacx.isSendingRubbish = true

        connect()

        assertEquals(TrainerTelemetry(150, 90.0, 36.0, 140), trainer.telemetry.value)
    }

    @Test
    fun `a trainer that stops sending stands still`() = runTest {
        connect()

        tacx.sendsData = false
        advanceTimeBy(5.seconds)

        assertEquals(TrainerTelemetry(0, 0.0, 0.0, 140), trainer.telemetry.value)
    }

    @Test
    fun `without simulation mode ERG works and basic resistance releases`() = runTest {
        tacx.capabilities = 0x03

        connect()
        assertEquals(TrainerCapabilities(roadGrade = false, isUntested = true), trainer.capabilities.value)
        assertContentEquals(FecPages.basicResistanceOff(), tacx.lastCommand)

        apply(TrainerLoad.TargetPower(180))
        assertContentEquals(FecPages.targetPower(180), tacx.written.last())
        apply(TrainerLoad.RoadGrade(4.0))
        assertContentEquals(FecPages.basicResistanceOff(), tacx.lastCommand)
    }

    @Test
    fun `without target power mode a target releases`() = runTest {
        tacx.capabilities = 0x05

        connect()
        apply(TrainerLoad.TargetPower(180))

        assertContentEquals(FecPages.trackResistance(0.0), tacx.lastCommand)
        assertEquals(TrainerCapabilities(targetPower = false, isUntested = true), trainer.capabilities.value)
    }

    @Test
    fun `a trainer that does not say what it can do gets both modes`() = runTest {
        tacx.capabilities = null

        connect()

        assertEquals(TrainerCapabilities(isUntested = true), trainer.capabilities.value)
    }

    @Test
    fun `an unknown cadence does not keep the last one`() = runTest {
        connect()

        tacx.cadence = 0xFF
        tacx.watts = 0
        advanceTimeBy(1.seconds)

        assertNull(trainer.telemetry.value.cadenceRpm)
        assertFalse(trainer.telemetry.value.isPedaling)
    }

    @Test
    fun `stopping while the trainer is asked what it can do releases it`() = runTest {
        tacx.capabilities = null
        val connection = backgroundScope.launch { trainer.stayConnected() }
        advanceTimeBy(1.seconds)
        tacx.written.clear()

        connection.cancelAndJoin()

        assertPages(listOf(FecPages.basicResistanceOff(), FecPages.trackResistance(0.0)), tacx.commands)
        assertTrue(tacx.isClosed)
    }

    @Test
    fun `while unknown, both kinds of release are sent`() = runTest {
        tacx.capabilities = null
        connect()
        tacx.written.clear()

        apply(TrainerLoad.TargetPower(200))
        apply(TrainerLoad.Free)

        assertPages(listOf(FecPages.basicResistanceOff(), FecPages.trackResistance(0.0)), tacx.commands.drop(1))
    }

    @Test
    fun `a release the trainer did not accept is sent once more`() = runTest {
        connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        tacx.nextStatuses += 1
        apply(TrainerLoad.Free)
        advanceTimeBy(5.seconds)

        assertPages(List(2) { FecPages.trackResistance(0.0) }, tacx.commands)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    @Test
    fun `a release refused twice is followed by the other kind, and the connection is dropped`() = runTest {
        connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        tacx.commandStatus = 2
        apply(TrainerLoad.Free)
        advanceTimeBy(1500.milliseconds)

        val release = FecPages.trackResistance(0.0)
        val attempt = listOf(release, release, FecPages.basicResistanceOff())
        // Tried once more before the connection is given up.
        assertPages(attempt + attempt, tacx.commands)
        assertEquals(TrainerLink.LOST, trainer.link.value)
    }

    @Test
    fun `the status of an earlier grade does not confirm a lost release`() = runTest {
        connect()
        apply(TrainerLoad.RoadGrade(8.0))
        tacx.written.clear()

        tacx.losesNextRelease = true
        apply(TrainerLoad.Free)
        advanceTimeBy(5.seconds)

        assertPages(List(2) { FecPages.trackResistance(0.0) }, tacx.commands)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    @Test
    fun `an uninitialised command status is left alone`() = runTest {
        tacx.commandStatus = 0xFF
        connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        apply(TrainerLoad.Free)
        advanceTimeBy(10.seconds)

        assertPages(listOf(FecPages.trackResistance(0.0)), tacx.commands)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    @Test
    fun `a trainer that echoes something else is asked twice and kept`() = runTest {
        tacx.echoesData = false
        connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        apply(TrainerLoad.Free)
        advanceTimeBy(10.seconds)

        assertPages(List(2) { FecPages.trackResistance(0.0) }, tacx.commands)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    @Test
    fun `a release that got lost is sent again when stopping`() = runTest {
        val connection = connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        tacx.losesNextRelease = true
        connection.cancelAndJoin()

        assertPages(List(2) { FecPages.trackResistance(0.0) }, tacx.commands)
    }

    @Test
    fun `a trainer that never tells the command status is not asked over and over`() = runTest {
        tacx.commandStatus = null
        connect()
        apply(TrainerLoad.TargetPower(250))
        tacx.written.clear()

        apply(TrainerLoad.Free)
        advanceTimeBy(10.seconds)

        assertPages(listOf(FecPages.trackResistance(0.0)), tacx.commands)
        assertEquals(2, tacx.written.size)
        assertEquals(TrainerLink.READY, trainer.link.value)
    }

    private fun TestScope.connect(): Job {
        val job = backgroundScope.launch { trainer.stayConnected() }
        advanceTimeBy(5.seconds)
        assertEquals(TrainerLink.READY, trainer.link.value)
        return job
    }

    private fun TestScope.apply(load: TrainerLoad) {
        trainer.apply(load)
        advanceTimeBy(100.milliseconds)
    }

    private fun assertPages(expected: List<ByteArray>, actual: List<ByteArray>) =
        assertEquals(expected.map { it.toList() }, actual.map { it.toList() })
}

/** Stands in for the trainer: sends its two data pages and answers the request for its capabilities. */
private class FakeTacx {
    var isReachable = true
    var sendsData = true
    var failsWrites = false
    var isSendingRubbish = false
    var capabilities: Int? = 0x07
    var cadence = 0x5A
    var watts = 150
    var isClosed = false
    var commandStatus: Int? = 0
    /** Answered before [commandStatus] is. */
    val nextStatuses = mutableListOf<Int>()
    var echoesData = true
    var losesNextRelease = false
    val written = mutableListOf<ByteArray>()

    /** What sets a resistance, as opposed to questions and settings. */
    val commands get() = written.filter { it[0] in 0x30..0x33 && it[0] != 0x32.toByte() }
    val lastCommand get() = commands.last()
    private var isAsked = false
    private var isAskedForStatus = false
    private var lastReceived: ByteArray? = null

    fun connect(): FecConnection {
        if (!isReachable) throw IOException("Out of reach")
        return Connection()
    }

    private inner class Connection : FecConnection {
        override val messages: Flow<ByteArray> = flow {
            while (true) {
                delay(250.milliseconds)
                if (!isReachable) throw IOException("Link lost")
                if (isSendingRubbish) emit(bytes(0xA4, 0x09, 0x4E))
                val offered = capabilities
                if (isAsked && offered != null) {
                    isAsked = false
                    emit(broadcast(bytes(0x36, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, offered)))
                }
                if (isAskedForStatus) {
                    val status = nextStatuses.removeFirstOrNull() ?: commandStatus
                    if (status != null) {
                        isAskedForStatus = false
                        emit(broadcast(commandStatusPage(status)))
                    }
                }
                if (!sendsData) continue
                emit(broadcast(bytes(0x10, 0x19, 0x04, 0x00, 0x10, 0x27, 0x8C, 0x24)))
                emit(broadcast(bytes(0x19, 0x01, cadence, 0x00, 0x00, watts, watts shr 8, 0x30)))
            }
        }

        override suspend fun write(message: ByteArray) {
            if (!isReachable || failsWrites) throw IOException("Write failed")
            val page = checkNotNull(AntMessage.pageOf(message))
            written += page
            if (page[0] == 0x46.toByte()) {
                if (page[6] == 0x47.toByte()) isAskedForStatus = true else isAsked = true
            } else if (page[0] in 0x30..0x33) {
                if (losesNextRelease) losesNextRelease = false else lastReceived = page
            }
        }

        override fun close() {
            isClosed = true
        }
    }

    /** Bytes 4 to 7 are those of the command. */
    private fun commandStatusPage(status: Int): ByteArray {
        val command = lastReceived ?: ByteArray(8) { 0xFF.toByte() }
        val echo = if (echoesData) command.copyOfRange(4, 8) else ByteArray(4)
        return bytes(0x47, command[0].toInt(), 0x01, status) + echo
    }

    private fun broadcast(page: ByteArray): ByteArray {
        val message = bytes(0xA4, 0x09, 0x4E, 0x05) + page
        return message + message.fold(0) { sum, byte -> sum xor byte.toInt() }.toByte()
    }
}
