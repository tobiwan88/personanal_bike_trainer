package io.github.tobiwan88.velopace.fec

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.TrainerSession
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A Tacx trainer speaking FE-C over Bluetooth. Not yet tried on real hardware. */
internal class FecSession(private val connection: FecConnection, private val riderWeightKg: Double) : TrainerSession {
    private val pages: Flow<ByteArray> = connection.messages.mapNotNull(AntMessage::pageOf)

    /** Speed and heart rate come in a page of their own and go out with the next cadence and power. */
    override val telemetry: Flow<TrainerTelemetry> = flow {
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

    override var capabilities = TrainerCapabilities(isUntested = true)
        private set

    private var hasBasicResistance = false

    override suspend fun takeControl() {
        // A trainer that does not answer is taken to do what every FE-C trainer should.
        askForCapabilities()?.let {
            capabilities = capabilities.copy(targetPower = it.targetPower, roadGrade = it.simulation)
            hasBasicResistance = it.basicResistance
        }
        send(FecPages.userConfiguration(riderWeightKg))
        if (capabilities.roadGrade) send(FecPages.windResistance())
        apply(TrainerLoad.Free)
    }

    override suspend fun apply(load: TrainerLoad) {
        val page = when {
            load is TrainerLoad.TargetPower && capabilities.targetPower -> FecPages.targetPower(load.watts)
            load is TrainerLoad.RoadGrade && capabilities.roadGrade -> FecPages.trackResistance(load.percent)
            else -> release() ?: return
        }
        send(page)
    }

    private fun release(): ByteArray? = when {
        capabilities.roadGrade -> FecPages.trackResistance(0.0)
        hasBasicResistance -> FecPages.basicResistanceOff()
        capabilities.targetPower -> FecPages.targetPower(0)
        else -> null
    }

    private suspend fun askForCapabilities(): FecPages.Offered? {
        send(FecPages.request(FecPages.CAPABILITIES))
        val answer = withTimeoutOrNull(ANSWER_TIMEOUT) { pages.first { it[0] == FecPages.CAPABILITIES } }
        return answer?.let(FecPages::offeredBy)
    }

    /** Not cancellable, so that a release never overlaps with a write still in flight. */
    private suspend fun send(page: ByteArray) {
        withContext(NonCancellable) {
            withTimeoutOrNull(WRITE_TIMEOUT) { connection.write(AntMessage.acknowledged(page)) }
        } ?: throw IOException("Writing to the trainer timed out")
    }

    override fun close() = connection.close()

    private companion object {
        val ANSWER_TIMEOUT = 2.seconds
        val WRITE_TIMEOUT = 3.seconds
    }
}
