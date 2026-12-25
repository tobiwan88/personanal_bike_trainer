package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class WorkoutKind(val isHard: Boolean) {
    RECOVERY(false),
    ENDURANCE(false),
    TEMPO(false),
    SWEET_SPOT(true),
    THRESHOLD(true),
    LONG_INTERVALS(true),
    FOUR_BY_FOUR(true),
    SHORT_INTERVALS(true),
}

/** The built-in workouts, sized to the time the rider has. */
object WorkoutLibrary {
    fun workout(kind: WorkoutKind, minutesPerRide: Int): Workout = when (kind) {
        WorkoutKind.RECOVERY -> Workout("Recovery spin", listOf(hold(30.minutes, 52.0)))
        WorkoutKind.ENDURANCE -> framed("Endurance", hold((minutesPerRide - FRAME_MINUTES).coerceAtLeast(15).minutes, 65.0))
        WorkoutKind.TEMPO -> framed("Tempo 2 × 15", repeated(2, hold(15.minutes, 80.0), hold(5.minutes, 55.0)))
        WorkoutKind.SWEET_SPOT -> framed("Sweet spot 3 × 10", repeated(3, hold(10.minutes, 90.0), hold(4.minutes, 55.0)))
        WorkoutKind.THRESHOLD -> framed("Threshold 3 × 10", repeated(3, hold(10.minutes, 97.0), hold(5.minutes, 55.0)))
        WorkoutKind.LONG_INTERVALS -> {
            val minutes = when {
                minutesPerRide >= 55 -> 8
                minutesPerRide >= 45 -> 6
                else -> 4
            }
            framed("Long intervals 4 × $minutes", repeated(4, hold(minutes.minutes, 105.0), hold(2.minutes, 50.0)))
        }
        WorkoutKind.FOUR_BY_FOUR -> framed("4 × 4", repeated(4, hold(4.minutes, 110.0), hold(3.minutes, 50.0)))
        WorkoutKind.SHORT_INTERVALS -> {
            val set = List(13) { listOf(hold(30.seconds, 118.0), hold(15.seconds, 50.0)) }.flatten()
            val sets = if (minutesPerRide >= 45) 3 else 2
            val main = List(sets) { if (it == 0) set else listOf(hold(3.minutes, 50.0)) + set }.flatten()
            framed("Short intervals 30/15", main)
        }
    }

    fun ftpTest(test: FtpTest): Workout = when (test) {
        // One-minute steps until the rider cannot hold the next one.
        FtpTest.RAMP -> Workout(
            "FTP ramp test",
            listOf(hold(5.minutes, 45.0)) + List(20) { hold(1.minutes, 52.0 + it * 6) },
        )
        // The test block is ridden without a target, so the rider paces it.
        FtpTest.TWENTY_MINUTES -> Workout(
            "FTP 20 minute test",
            listOf(
                WorkoutStep(15.minutes, StepTarget.FtpPercent(45.0, 75.0)),
                hold(5.minutes, 100.0),
                hold(10.minutes, 50.0),
                WorkoutStep(20.minutes, StepTarget.FreeRide),
                hold(5.minutes, 45.0),
            ),
        )
    }

    private fun framed(name: String, vararg main: WorkoutStep) = framed(name, main.toList())

    private fun framed(name: String, main: List<WorkoutStep>) = Workout(
        name,
        listOf(WorkoutStep(WARM_UP, StepTarget.FtpPercent(45.0, 70.0))) + main +
            WorkoutStep(COOL_DOWN, StepTarget.FtpPercent(60.0, 40.0)),
    )

    private fun repeated(times: Int, work: WorkoutStep, rest: WorkoutStep) =
        List(times) { if (it < times - 1) listOf(work, rest) else listOf(work) }.flatten()

    private fun hold(duration: Duration, ftpPercent: Double) = WorkoutStep(duration, StepTarget.FtpPercent(ftpPercent))

    private val WARM_UP = 8.minutes
    private val COOL_DOWN = 5.minutes
    private const val FRAME_MINUTES = 13
}
