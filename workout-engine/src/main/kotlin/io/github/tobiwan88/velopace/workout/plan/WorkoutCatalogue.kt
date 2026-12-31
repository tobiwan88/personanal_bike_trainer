package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.LONG_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.RECOVERY
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SWEET_SPOT
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.TEMPO
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.THRESHOLD
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.VO2_MAX
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class WorkoutCategory { RECOVERY, ENDURANCE, TEMPO, SWEET_SPOT, THRESHOLD, VO2_MAX }

/** [isStudied] is set for interval formats that were tested in trials. The exact targets are practice. */
enum class WorkoutKind(val category: WorkoutCategory, val isHard: Boolean, val isStudied: Boolean = false) {
    RECOVERY(WorkoutCategory.RECOVERY, false),
    ENDURANCE(WorkoutCategory.ENDURANCE, false),
    TEMPO(WorkoutCategory.TEMPO, false),
    SWEET_SPOT(WorkoutCategory.SWEET_SPOT, true),
    THRESHOLD(WorkoutCategory.THRESHOLD, true),
    LONG_INTERVALS(WorkoutCategory.VO2_MAX, true, isStudied = true),
    VO2_MAX(WorkoutCategory.VO2_MAX, true, isStudied = true),
    SHORT_INTERVALS(WorkoutCategory.VO2_MAX, true, isStudied = true),
}

data class CatalogueWorkout(val kind: WorkoutKind, val workout: Workout)

/** The built-in workouts, from easy to hard within each category. */
object WorkoutCatalogue {
    val workouts: List<CatalogueWorkout> = listOf(
        entry(RECOVERY, "Short recovery spin", listOf(hold(20.minutes, 52.0))),
        entry(RECOVERY, "Recovery spin", listOf(hold(30.minutes, 52.0))),
        endurance(20),
        endurance(30),
        endurance(45),
        framed(ENDURANCE, "Rolling endurance", List(4) { listOf(hold(5.minutes, 63.0), hold(5.minutes, 73.0)) }.flatten()),
        endurance(60),
        endurance(75),
        endurance(90),
        endurance(120),
        endurance(150),
        endurance(180),
        intervals(TEMPO, "Tempo 2 × 7", 2, hold(7.minutes, 80.0), hold(3.minutes, 55.0)),
        intervals(TEMPO, "Tempo 3 × 8", 3, hold(8.minutes, 80.0), hold(3.minutes, 55.0)),
        intervals(TEMPO, "Tempo 2 × 15", 2, hold(15.minutes, 80.0), hold(5.minutes, 55.0)),
        intervals(TEMPO, "Tempo 2 × 18", 2, hold(18.minutes, 83.0), hold(4.minutes, 55.0)),
        intervals(SWEET_SPOT, "Sweet spot 2 × 7", 2, hold(7.minutes, 91.0), hold(3.minutes, 55.0)),
        intervals(SWEET_SPOT, "Sweet spot 3 × 8", 3, hold(8.minutes, 89.0), hold(3.minutes, 55.0)),
        intervals(SWEET_SPOT, "Sweet spot 3 × 10", 3, hold(10.minutes, 90.0), hold(4.minutes, 55.0)),
        intervals(SWEET_SPOT, "Sweet spot 3 × 12", 3, hold(12.minutes, 90.0), hold(4.minutes, 55.0)),
        intervals(SWEET_SPOT, "Sweet spot 2 × 20", 2, hold(20.minutes, 90.0), hold(5.minutes, 55.0)),
        overUnders(sets = 2),
        intervals(THRESHOLD, "Threshold 3 × 8", 3, hold(8.minutes, 95.0), hold(3.minutes, 55.0)),
        overUnders(sets = 3),
        intervals(THRESHOLD, "Threshold 3 × 10", 3, hold(10.minutes, 98.0), hold(4.minutes, 55.0)),
        intervals(THRESHOLD, "Threshold 2 × 18", 2, hold(18.minutes, 98.0), hold(5.minutes, 55.0)),
        overUnders(sets = 4),
        longIntervals(4, times = 3),
        longIntervals(4),
        shortIntervals(sets = 2),
        intervals(VO2_MAX, "VO₂max 4 × 4", 4, hold(4.minutes, 112.0), hold(3.minutes, 50.0)),
        longIntervals(6),
        shortIntervals(sets = 3),
        longIntervals(8),
        intervals(VO2_MAX, "VO₂max 5 × 5", 5, hold(5.minutes, 110.0), hold(4.minutes, 50.0)),
    )

    fun of(kind: WorkoutKind): List<CatalogueWorkout> = workouts.filter { it.kind == kind }.sortedBy { it.workout.duration }

    /** The longest workout of [kind] that fits the rider's time, or the shortest one there is. */
    fun entry(kind: WorkoutKind, minutesPerRide: Int): CatalogueWorkout {
        val ofKind = of(kind)
        return ofKind.lastOrNull { it.workout.duration <= minutesPerRide.minutes } ?: ofKind.first()
    }

    fun pick(kind: WorkoutKind, minutesPerRide: Int): Workout = entry(kind, minutesPerRide).workout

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

    private fun endurance(minutes: Int) =
        framed(ENDURANCE, "Endurance $minutes", listOf(hold(minutes.minutes - WARM_UP - COOL_DOWN, 65.0)))

    private fun longIntervals(minutes: Int, times: Int = 4) = intervals(
        LONG_INTERVALS,
        "Long intervals $times × $minutes",
        times,
        hold(minutes.minutes, 105.0),
        hold(2.minutes, 50.0),
    )

    private fun shortIntervals(sets: Int): CatalogueWorkout {
        val set = List(13) { listOf(hold(30.seconds, 118.0), hold(15.seconds, 50.0)) }.flatten()
        val main = List(sets) { if (it == 0) set else listOf(hold(3.minutes, 50.0)) + set }.flatten()
        return framed(SHORT_INTERVALS, "30/15 × $sets sets", main)
    }

    /** Alternates just below and above threshold without a break inside a set. */
    private fun overUnders(sets: Int): CatalogueWorkout {
        val set = List(3) { listOf(hold(2.minutes, 95.0), hold(1.minutes, 105.0)) }.flatten()
        val main = List(sets) { if (it == 0) set else listOf(hold(4.minutes, 55.0)) + set }.flatten()
        return framed(THRESHOLD, "Over-unders $sets × 9", main)
    }

    private fun intervals(kind: WorkoutKind, name: String, times: Int, work: WorkoutStep, rest: WorkoutStep) =
        framed(kind, name, List(times) { if (it < times - 1) listOf(work, rest) else listOf(work) }.flatten())

    private fun framed(kind: WorkoutKind, name: String, main: List<WorkoutStep>) = entry(
        kind,
        name,
        listOf(WorkoutStep(WARM_UP, StepTarget.FtpPercent(45.0, 70.0))) + main +
            WorkoutStep(COOL_DOWN, StepTarget.FtpPercent(60.0, 40.0)),
    )

    private fun entry(kind: WorkoutKind, name: String, steps: List<WorkoutStep>) =
        CatalogueWorkout(kind, Workout(name, steps))

    private fun hold(duration: Duration, ftpPercent: Double) = WorkoutStep(duration, StepTarget.FtpPercent(ftpPercent))
}

private val WARM_UP = 8.minutes
private val COOL_DOWN = 5.minutes
