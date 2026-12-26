package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RideStats
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.StepTarget
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class TrainingAdvisorTest {
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)
    private val thursday = LocalDate.of(2027, 1, 7)

    private fun hard(daysAgo: Long) = PastRide(thursday.minusDays(daysAgo), hardSeconds = 900)

    private fun easy(daysAgo: Long) = PastRide(thursday.minusDays(daysAgo), hardSeconds = 0)

    private fun today(vararg rides: PastRide, condition: Condition? = null, settings: RiderSettings = this.settings) =
        TrainingAdvisor.advise(settings, rides.toList(), condition, thursday).today

    @Test
    fun `first match of the rules decides today`() {
        assertEquals(Suggestion(WorkoutKind.LONG_INTERVALS, Reason.NEXT_IN_WEEK), today())
        assertEquals(Suggestion(null, Reason.ILL), today(condition = Condition.ILL))
        assertEquals(Suggestion(null, Reason.ALREADY_RIDDEN), today(easy(0)))
        assertEquals(Suggestion(WorkoutKind.RECOVERY, Reason.TIRED), today(condition = Condition.TIRED))
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.AFTER_HARD_DAY), today(hard(1)))
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.HARD_ENOUGH), today(hard(3), hard(5)))
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.AFTER_BREAK), today(easy(14)))
        assertEquals(
            Suggestion(WorkoutKind.ENDURANCE, Reason.MEDICAL_CLEARANCE),
            today(settings = settings.copy(needsMedicalClearance = true)),
        )
    }

    @Test
    fun `a high effort rating makes a ride hard`() {
        assertEquals(Reason.AFTER_HARD_DAY, today(easy(1).copy(effort = 8)).reason)
    }

    @Test
    fun `an FTP test makes a ride hard, however short its hard part`() {
        assertEquals(Reason.AFTER_HARD_DAY, today(easy(1).copy(isFtpTest = true)).reason)
    }

    @Test
    fun `sweet spot 2 x 7 counts as hard even ridden a little under its target`() {
        val workout = WorkoutCatalogue.pick(WorkoutKind.SWEET_SPOT, minutesPerRide = 30)
        val watts = workout.steps.flatMap { step ->
            val percent = (step.target as StepTarget.FtpPercent).start
            List(step.duration.inWholeSeconds.toInt()) { (percent * 0.97 / 100 * settings.ftpWatts).toInt() }
        }
        val stats = RideStats.of(watts.mapIndexed { second, it -> RideSample(second * 1000L, powerWatts = it) }, 200)

        assertEquals("Sweet spot 2 × 7", workout.name)
        assertTrue(PastRide(thursday, stats.hardSeconds).isHard)
    }

    @Test
    fun `week ticks off matching rides and forgets last week`() {
        val week = TrainingAdvisor.advise(settings, listOf(hard(2), hard(5)), null, thursday).week

        assertEquals(listOf(true, false, false), week.map { it.isDone })
    }

    @Test
    fun `picks the longest workout of a kind that fits`() {
        val picked = WorkoutCatalogue.pick(WorkoutKind.LONG_INTERVALS, minutesPerRide = 45)

        assertEquals("Long intervals 4 × 6", picked.name)
        WorkoutKind.entries.forEach {
            assertTrue(WorkoutCatalogue.pick(it, minutesPerRide = 60).duration <= 60.minutes, it.name)
        }
    }

    @Test
    fun `over-unders come short, medium and long, just below and above threshold`() {
        val overUnders = WorkoutCatalogue.of(WorkoutKind.THRESHOLD).map { it.workout }.filter { it.name.startsWith("Over") }

        assertEquals(listOf(35, 48, 61), overUnders.map { it.duration.inWholeMinutes.toInt() })
        overUnders.forEach { workout ->
            val work = workout.steps.drop(1).dropLast(1).map { it.target as StepTarget.FtpPercent }
            assertEquals(setOf(55.0, 95.0, 105.0), work.map { it.start }.toSet() + 55.0)
        }
    }

    @Test
    fun `catalogue names are unique and each category goes from easy to hard`() {
        val names = WorkoutCatalogue.workouts.map { it.workout.name }

        assertEquals(names.distinct(), names)
    }

    @Test
    fun `ftp estimate takes the best window and ignores short rides`() {
        fun samples(seconds: Int, watts: Int) = List(seconds) { RideSample(it * 1000L, powerWatts = watts) }

        assertEquals(225, FtpTest.RAMP.estimateWatts(samples(420, 150) + samples(60, 300)))
        assertNull(FtpTest.RAMP.estimateWatts(samples(400, 300)))
        assertEquals(190, FtpTest.TWENTY_MINUTES.estimateWatts(samples(1500, 120) + samples(1200, 200)))
    }
}
