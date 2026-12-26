package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.TargetRefusedException
import io.github.tobiwan88.velopace.trainer.TrainerSession
import java.io.IOException
import java.util.logging.Logger
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Trainers differ in what they accept. Only what one does not support is taken away from it.
 * Without simulation mode, the resistance is released with the lightest target power.
 */
internal class FtmsSession(private val connection: FtmsConnection) : TrainerSession {
    override val telemetry: Flow<TrainerTelemetry> = connection.indoorBikeData.mapNotNull(IndoorBikeData::parse)

    override var capabilities = TrainerCapabilities()
        private set

    private var supportedPowerWatts: IntRange? = null

    /** Set by a refused grade, so that a later, different one does not hit the rider out of nowhere. */
    private var isHeldFlat = false

    override suspend fun takeControl() {
        if (request(ControlPoint.requestControl) != ControlPoint.SUCCESS) {
            throw FtmsException("The trainer did not give up control")
        }
        // A trainer that is already running may refuse this.
        request(ControlPoint.startOrResume)
        // Release before anything else is asked: the trainer may still hold the load of a lost connection.
        var flat = request(ControlPoint.setLoad(TrainerLoad.Free))
        // Anything but "not supported" may pass.
        if (flat != ControlPoint.SUCCESS && flat != ControlPoint.NOT_SUPPORTED) {
            flat = request(ControlPoint.setLoad(TrainerLoad.Free))
        }
        supportedPowerWatts = readSupportedPower()
        if (flat == ControlPoint.SUCCESS) return
        // Without a flat road on this connection, the lightest target releases.
        capabilities = capabilities.copy(roadGrade = false)
        val light = release()?.let { request(it) }
        if (light == ControlPoint.SUCCESS) return
        // A trainer that takes no load at all has none to release.
        if (flat != ControlPoint.NOT_SUPPORTED || light != ControlPoint.NOT_SUPPORTED) {
            throw FtmsException("The resistance could not be released")
        }
        capabilities = capabilities.copy(targetPower = false)
    }

    override suspend fun apply(load: TrainerLoad) {
        if (load !is TrainerLoad.RoadGrade || abs(load.percent) <= NEARLY_FLAT_PERCENT) isHeldFlat = false
        if (isHeldFlat) return
        val wanted = requestFor(load) ?: return
        val result = request(wanted)
        if (result == ControlPoint.SUCCESS) return
        // Taken over again on the next connection.
        if (result == ControlPoint.CONTROL_NOT_PERMITTED) {
            if (load is TrainerLoad.TargetPower) throw TargetRefusedException()
            throw FtmsException("Control was lost")
        }
        if (result == ControlPoint.NOT_SUPPORTED) forget(wanted)
        release()?.let {
            if (request(it) != ControlPoint.SUCCESS) throw FtmsException("The resistance could not be released")
        }
        if (result == ControlPoint.NOT_SUPPORTED) return
        // The ride believes the trainer holds its target. Only a new connection makes it ramp up to it again.
        if (load is TrainerLoad.TargetPower) throw TargetRefusedException()
        if (load is TrainerLoad.RoadGrade) isHeldFlat = true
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

    /**
     * Null if the trainer does not tell, also when reading fails.
     * Not cancellable, as the release that follows a stop must not overlap with a read still in flight.
     */
    private suspend fun readSupportedPower(): IntRange? = withContext(NonCancellable) {
        withTimeoutOrNull(RESPONSE_TIMEOUT) {
            try {
                connection.readSupportedPowerRange()?.let(SupportedPowerRange::parse)
            } catch (_: IOException) {
                null
            }
        }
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

        /** Going back to a grade this close to the released trainer is no jolt. */
        const val NEARLY_FLAT_PERCENT = 1.0
    }
}
