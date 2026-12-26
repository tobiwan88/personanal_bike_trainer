package io.github.tobiwan88.velopace.simulator

import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.ftms.FtmsConnection
import io.github.tobiwan88.velopace.ftms.FtmsException
import io.github.tobiwan88.velopace.ftms.FtmsTransport
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

class SimulatedFtmsTransport(
    val rider: SimulatedRider = SimulatedRider(),
    private val supportedPowerWatts: IntRange = 0..2300,
    private val hasTargetPower: Boolean = true,
    private val hasSimulationMode: Boolean = true,
) : FtmsTransport {
    @Volatile var isReachable = true

    @Volatile var sendsTelemetry = true

    private val mutableLoad = MutableStateFlow<TrainerLoad>(TrainerLoad.Free)
    val load: StateFlow<TrainerLoad> = mutableLoad.asStateFlow()

    override suspend fun connect(): FtmsConnection {
        delay(CONNECT_DURATION)
        requireReachable()
        return Connection()
    }

    private fun requireReachable() {
        if (!isReachable) throw FtmsException("Simulated trainer is out of reach")
    }

    private inner class Connection : FtmsConnection {
        private var hasControl = false

        override val indoorBikeData: Flow<ByteArray> = flow {
            while (true) {
                delay(TELEMETRY_INTERVAL)
                requireReachable()
                rider.ride(load.value, TELEMETRY_INTERVAL)
                if (sendsTelemetry) emit(encodeIndoorBikeData())
            }
        }

        override suspend fun readSupportedPowerRange(): ByteArray = ByteBuffer.allocate(6)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(supportedPowerWatts.first.toShort())
            .putShort(supportedPowerWatts.last.toShort())
            .putShort(1)
            .array()

        override suspend fun requestControlPoint(request: ByteArray): ByteArray {
            delay(RESPONSE_LATENCY)
            requireReachable()
            return byteArrayOf(RESPONSE, request[0], handle(request))
        }

        private fun handle(request: ByteArray): Byte {
            val parameters = ByteBuffer.wrap(request).order(ByteOrder.LITTLE_ENDIAN).position(1) as ByteBuffer
            if (request[0] == REQUEST_CONTROL) hasControl = true
            if (!hasControl) return CONTROL_NOT_PERMITTED
            when (request[0]) {
                REQUEST_CONTROL, START_OR_RESUME -> Unit
                SET_TARGET_POWER -> {
                    if (!hasTargetPower) return NOT_SUPPORTED
                    mutableLoad.value = TrainerLoad.TargetPower(parameters.short.toInt())
                }
                SET_INDOOR_BIKE_SIMULATION -> {
                    if (!hasSimulationMode) return NOT_SUPPORTED
                    parameters.short
                    mutableLoad.value = TrainerLoad.RoadGrade(parameters.short / 100.0)
                }
                else -> return NOT_SUPPORTED
            }
            return SUCCESS
        }

        override fun close() = Unit
    }

    private fun encodeIndoorBikeData(): ByteArray = ByteBuffer.allocate(9)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort(SPEED_CADENCE_POWER_AND_HEART_RATE)
        .putShort((rider.speedKph * 100).roundToInt().toShort())
        .putShort((rider.cadenceRpm * 2).roundToInt().toShort())
        .putShort(rider.powerWatts.roundToInt().toShort())
        .put(rider.heartRateBpm.roundToInt().toByte())
        .array()

    private companion object {
        const val REQUEST_CONTROL: Byte = 0x00
        const val SET_TARGET_POWER: Byte = 0x05
        const val START_OR_RESUME: Byte = 0x07
        const val SET_INDOOR_BIKE_SIMULATION: Byte = 0x11
        const val RESPONSE: Byte = 0x80.toByte()
        const val SUCCESS: Byte = 0x01
        const val NOT_SUPPORTED: Byte = 0x02
        const val CONTROL_NOT_PERMITTED: Byte = 0x05
        const val SPEED_CADENCE_POWER_AND_HEART_RATE: Short = 0x0244

        val CONNECT_DURATION = 300.milliseconds
        val RESPONSE_LATENCY = 30.milliseconds
        val TELEMETRY_INTERVAL = 250.milliseconds
    }
}
