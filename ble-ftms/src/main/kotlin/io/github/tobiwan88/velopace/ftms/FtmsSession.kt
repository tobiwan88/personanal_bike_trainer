package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.TrainerSession
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Trainers differ in what they accept, so a refusal only takes away what was refused.
 * Without simulation mode, the resistance is released with the lightest target power.
 */
internal class FtmsSession(private val connection: FtmsConnection) : TrainerSession {
    override val telemetry: Flow<TrainerTelemetry> = connection.indoorBikeData.mapNotNull(IndoorBikeData::parse)

    override var capabilities = TrainerCapabilities()
        private set

    private var supportedPowerWatts: IntRange? = null

    override suspend fun takeControl() {
        supportedPowerWatts = readSupportedPower()
        if (request(ControlPoint.requestControl) != ControlPoint.SUCCESS) {
            throw FtmsException("The trainer did not give up control")
        }
        // A trainer that is already running may refuse this.
        request(ControlPoint.startOrResume)
        if (request(ControlPoint.setLoad(TrainerLoad.Free)) != ControlPoint.SUCCESS) {
            capabilities = capabilities.copy(roadGrade = false)
            val canSetPower = release()?.let { request(it) } == ControlPoint.SUCCESS
            capabilities = capabilities.copy(targetPower = canSetPower)
        }
    }

    override suspend fun apply(load: TrainerLoad) {
        val wanted = requestFor(load) ?: return
        val result = request(wanted)
        if (result == ControlPoint.SUCCESS) return
        // Taken over again on the next connection.
        if (result == ControlPoint.CONTROL_NOT_PERMITTED) throw FtmsException("Control was lost")
        if (result == ControlPoint.NOT_SUPPORTED) forget(wanted)
        val release = release() ?: return
        if (request(release) != ControlPoint.SUCCESS) throw FtmsException("The resistance could not be released")
    }

    private fun requestFor(load: TrainerLoad): ByteArray? = when {
        load is TrainerLoad.TargetPower && capabilities.targetPower -> ControlPoint.setLoad(limitToSupported(load))
        load is TrainerLoad.RoadGrade && capabilities.roadGrade -> ControlPoint.setLoad(load)
        else -> release()
    }

    /** Null if the trainer takes no load at all, so that there is none to release. */
    private fun release(): ByteArray? = when {
        capabilities.roadGrade -> ControlPoint.setLoad(TrainerLoad.Free)
        capabilities.targetPower -> {
            val lightest = supportedPowerWatts?.first ?: LIGHT_WATTS
            ControlPoint.setLoad(TrainerLoad.TargetPower(lightest))
        }
        else -> null
    }

    private fun forget(refused: ByteArray) {
        capabilities = if (ControlPoint.isSimulation(refused)) {
            capabilities.copy(roadGrade = false)
        } else {
            capabilities.copy(targetPower = false)
        }
    }

    private fun limitToSupported(load: TrainerLoad.TargetPower) =
        supportedPowerWatts?.let { load.copy(watts = load.watts.coerceIn(it)) } ?: load

    private suspend fun readSupportedPower(): IntRange? {
        val range = withTimeoutOrNull(RESPONSE_TIMEOUT) { connection.readSupportedPowerRange() }
        return range?.let(SupportedPowerRange::parse)
    }

    /** The result code of the trainer's answer. */
    private suspend fun request(request: ByteArray): Byte {
        val response = withContext(NonCancellable) {
            withTimeoutOrNull(RESPONSE_TIMEOUT) { connection.requestControlPoint(request) }
        } ?: throw FtmsException("Control point response timed out")
        val result = ControlPoint.resultOf(request, response)
            ?: throw FtmsException("Control point response did not match the request")
        if (result != ControlPoint.SUCCESS) {
            log.warning("Control point refused opcode 0x%02x with result 0x%02x".format(request[0], result))
        }
        return result
    }

    override fun close() = connection.close()

    private companion object {
        val log: Logger = Logger.getLogger("VeloPace.Ftms")
        val RESPONSE_TIMEOUT = 3.seconds

        /** Hardly any resistance, for a trainer that does not tell its lowest target. */
        const val LIGHT_WATTS = 25
    }
}
