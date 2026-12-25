package io.github.tobiwan88.biketrainer.simulator

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class UnreliableRideTest {
    private val intervals = Workout(
        "intervals",
        List(8) {
            listOf(
                WorkoutStep(3.minutes, StepTarget.FtpPercent(120.0)),
                WorkoutStep(2.minutes, StepTarget.FtpPercent(50.0)),
            )
        }.flatten(),
    )

    @Test
    fun `random failures never cause a resistance jump or trap a slow rider`() {
        repeat(20) { seed -> runTest { rideWithFailures(Random(seed)) } }
    }

    private suspend fun TestScope.rideWithFailures(random: Random) {
        val transport = SimulatedFtmsTransport()
        val trainer = FtmsTrainer(transport)
        val ride = WorkoutRide(trainer, intervals, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }

        var previousWatts = 0
        var slowFor = 0.seconds
        var elapsed = 0.seconds
        while (!ride.state.value.isFinished && elapsed < 2.minutes * 60) {
            transport.isReachable = random.staysOrRecovers(transport.isReachable)
            transport.sendsTelemetry = random.staysOrRecovers(transport.sendsTelemetry)
            if (random.nextInt(200) == 0) transport.rider.sustainablePowerWatts = random.nextInt(150, 400)
            if (random.nextInt(20) == 0) ride.resume()
            if (random.nextInt(60) == 0) ride.setErg(!ride.state.value.isErgOn)
            advanceTimeBy(STEP)
            elapsed += STEP

            val watts = (transport.load.value as? TrainerLoad.TargetPower)?.watts ?: 0
            val riderWatts = transport.rider.powerWatts.toInt()
            assertTrue(watts <= maxOf(previousWatts, riderWatts) + MAX_INCREASE_WATTS, "$previousWatts to $watts W at $elapsed")
            previousWatts = watts

            val isSlowUnderLoad = watts > 0 && transport.rider.cadenceRpm < 40 && trainer.link.value == TrainerLink.READY
            slowFor = if (isSlowUnderLoad) slowFor + STEP else 0.seconds
            assertTrue(slowFor < MAX_SLOW_UNDER_LOAD, "Trapped at $watts W for $slowFor at $elapsed")
        }
        assertTrue(ride.state.value.isFinished, "Ride never finished")
    }

    private fun Random.staysOrRecovers(isWorking: Boolean) = if (isWorking) nextInt(200) != 0 else nextInt(30) == 0

    private companion object {
        val STEP = 500.milliseconds
        val MAX_SLOW_UNDER_LOAD = 6.seconds
        const val MAX_INCREASE_WATTS = 60
    }
}
