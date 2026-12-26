package io.github.tobiwan88.velopace.fec

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.TrainerSession
import java.io.IOException
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A Tacx trainer speaking FE-C over Bluetooth. Not yet tried on real hardware. */
internal class FecSession(private val connection: FecConnection, private val riderWeightKg: Double) : TrainerSession {
    /** Whoever reads a command status, telemetry or the one waiting for it, leaves it here. */
    private val commandStatus = MutableStateFlow<ByteArray?>(null)

    private val pages: Flow<ByteArray> = connection.messages.mapNotNull(AntMessage::pageOf)
        .onEach { if (it[0] == FecPages.COMMAND_STATUS) commandStatus.value = it }

    /** Speed and heart rate come in a page of their own and go out with the next cadence and power. */
    override val telemetry: Flow<TrainerTelemetry> = flow {
        // A false positive of the compiler: the value changes below.
        @Suppress("CAN_BE_VAL")
        var general = TrainerTelemetry()
        pages.collect { page ->
            when (page[0]) {
                FecPages.GENERAL_DATA -> general = FecPages.general(page)
                FecPages.TRAINER_DATA -> {
                    val trainer = FecPages.trainer(page)
                    emit(trainer.copy(speedKph = general.speedKph, heartRateBpm = general.heartRateBpm))
                }
            }
        }
    }

    override val hasCompleteTelemetry = true

    override var capabilities = TrainerCapabilities(isUntested = true)
        private set

    /** Null until the trainer says what it can do. */
    private var offered: FecPages.Offered? = null

    override suspend fun takeControl() {
        // Release before anything else is asked: the trainer may still hold the load of a lost connection.
        releasePages().forEach { send(it) }
        // A trainer that does not answer is taken to do what every FE-C trainer should.
        offered = askForCapabilities()?.also {
            capabilities = capabilities.copy(targetPower = it.targetPower, roadGrade = it.simulation)
        }
        send(FecPages.userConfiguration(riderWeightKg))
        if (capabilities.roadGrade) send(FecPages.windResistance())
        apply(TrainerLoad.Free)
    }

    override suspend fun apply(load: TrainerLoad) = when {
        load is TrainerLoad.TargetPower && capabilities.targetPower -> send(FecPages.targetPower(load.watts))
        load is TrainerLoad.RoadGrade && capabilities.roadGrade -> send(FecPages.trackResistance(load.percent))
        else -> release()
    }

    /**
     * Sent once more unless the trainer confirms it. If refused then, the other kind of release is tried and the
     * connection given up. A trainer that does not say is left alone.
     */
    private suspend fun release() {
        val release = releasePages()
        val last = release.lastOrNull() ?: return
        release.forEach { send(it) }
        val first = askForCommandStatus() ?: return
        if (FecPages.isUnknown(first) || FecPages.isAccepted(first, last)) return
        log.warning("The trainer did not confirm the release, status %d".format(first[3]))
        release.forEach { send(it) }
        val second = askForCommandStatus() ?: return
        if (!FecPages.isRefused(second, last)) return
        val isBasicUseless = offered?.basicResistance == false || last.contentEquals(FecPages.basicResistanceOff())
        send(if (isBasicUseless) FecPages.targetPower(0) else FecPages.basicResistanceOff())
        throw IOException("The resistance could not be released")
    }

    private fun releasePages(): List<ByteArray> {
        val offered = offered
            ?: return listOf(FecPages.basicResistanceOff(), FecPages.trackResistance(0.0))
        val page = when {
            offered.simulation -> FecPages.trackResistance(0.0)
            offered.basicResistance -> FecPages.basicResistanceOff()
            offered.targetPower -> FecPages.targetPower(0)
            else -> null
        }
        return listOfNotNull(page)
    }

    private suspend fun askForCapabilities(): FecPages.Offered? {
        send(FecPages.request(FecPages.CAPABILITIES))
        val answer = withTimeoutOrNull(ANSWER_TIMEOUT) { pages.first { it[0] == FecPages.CAPABILITIES } }
        return answer?.let(FecPages::offeredBy)
    }

    private suspend fun askForCommandStatus(): ByteArray? {
        commandStatus.value = null
        send(FecPages.request(FecPages.COMMAND_STATUS, times = 1))
        val read = pages.filter { it[0] == FecPages.COMMAND_STATUS }
        return withTimeoutOrNull(STATUS_TIMEOUT) { merge(commandStatus.filterNotNull(), read).first() }
    }

    /** Not cancellable, so that a release never overlaps with a write still in flight. */
    private suspend fun send(page: ByteArray) {
        withContext(NonCancellable) {
            withTimeoutOrNull(WRITE_TIMEOUT) { connection.write(AntMessage.acknowledged(page)) }
        } ?: throw IOException("Writing to the trainer timed out")
    }

    override fun close() = connection.close()

    private companion object {
        val log: Logger = Logger.getLogger("VeloPace.Fec")
        val ANSWER_TIMEOUT = 2.seconds
        val STATUS_TIMEOUT = 1.seconds
        val WRITE_TIMEOUT = 3.seconds
    }
}
