package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.Workout
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class TrainingPlannerTest {
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0, minutesPerRide = 60)
    private val start = LocalDate.of(2027, 1, 6)

    private fun plan(weeks: Int = 5, settings: RiderSettings = this.settings) = TrainingPlan.of(settings, start, weeks)

    private fun day(week: Int, day: Int = 0) = start.plusWeeks(week.toLong()).plusDays(day.toLong())

    private fun hard(week: Int, day: Int = 0) = PastRide(day(week, day), hardSeconds = 900)

    private fun easy(week: Int, day: Int = 0) = PastRide(day(week, day), hardSeconds = 0)

    private fun weeks(
        settings: RiderSettings = this.settings,
        rides: List<PastRide> = emptyList(),
        today: LocalDate = start,
        weeks: Int = 5,
    ) = TrainingPlanner.weeks(plan(weeks, settings), settings, rides, today)

    private fun PlanWeek.names() = slots.map { it.workout.name }

    private fun allSettings() = TrainingGoal.entries.flatMap { goal ->
        (1..7).flatMap { rides ->
            listOf(20, 30, 35, 45, 60, 90, 180).flatMap { minutes ->
                listOf(false, true).map {
                    settings.copy(goal = goal, ridesPerWeek = rides, minutesPerRide = minutes, needsMedicalClearance = it)
                }
            }
        }
    }

    @Test
    fun `every week has the rides the rider asked for and at most two hard ones`() {
        allSettings().forEach { settings ->
            TrainingPlan.WEEKS.forEach { length ->
                val weeks = weeks(settings, weeks = length)

                assertEquals(length, weeks.size)
                assertEquals((0 until length).toList(), weeks.map { it.index })
                assertEquals(listOf(length - 1), weeks.filter { it.isEasier }.map { it.index })
                weeks.forEach { week ->
                    assertEquals(settings.ridesPerWeek, week.slots.size, "$settings")
                    assertTrue(week.slots.count { it.kind.isHard } <= if (week.isEasier) 1 else 2, "$settings $week")
                }
            }
        }
    }

    @Test
    fun `without medical clearance every ride is easy`() {
        allSettings().filter { it.needsMedicalClearance }.forEach { settings ->
            val kinds = weeks(settings, weeks = 6).flatMap { week -> week.slots.map { it.kind } }.toSet()

            assertTrue(kinds.all { it == WorkoutKind.ENDURANCE || it == WorkoutKind.RECOVERY }, "$settings $kinds")
        }
    }

    @Test
    fun `rides fit the time unless there is nothing that short`() {
        allSettings().forEach { settings ->
            weeks(settings, weeks = 6).flatMap { it.slots }.forEach { slot ->
                val shortest = WorkoutCatalogue.of(slot.kind).first().workout.duration
                val limit = maxOf(settings.minutesPerRide.minutes, shortest)

                assertTrue(slot.workout.duration <= limit, "$settings ${slot.workout.name}")
            }
        }
    }

    @Test
    fun `build weeks only get longer or harder`() {
        allSettings().forEach { settings ->
            TrainingPlan.WEEKS.forEach { length ->
                val build = weeks(settings, weeks = length).dropLast(1)
                repeat(settings.ridesPerWeek) { slot ->
                    build.map { it.slots[slot] }.groupBy { it.kind.track }.values.forEach { track ->
                        track.zipWithNext { before, after ->
                            val isLonger = after.workout.duration >= before.workout.duration
                            val isHarder = after.kind.isHard && after.workout.peak > before.workout.peak
                            // A longer ride may ease its target by a hair.
                            val isNoEasier = !after.kind.isHard || after.workout.peak >= before.workout.peak - 2
                            assertTrue(
                                isHarder || (isLonger && isNoEasier),
                                "$settings: ${before.workout.name} to ${after.workout.name}",
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the last week is shorter than the one before it, or as short`() {
        allSettings().forEach { settings ->
            TrainingPlan.WEEKS.forEach { length ->
                val weeks = weeks(settings, weeks = length)

                assertTrue(weeks[length - 1].duration() <= weeks[length - 2].duration(), "$length $settings")
            }
        }
    }

    @Test
    fun `hard rides get longer first and harder after that`() {
        val ftp = settings.copy(ridesPerWeek = 3)

        val weeks = weeks(ftp, weeks = 6)

        assertEquals(
            listOf("Long intervals 4 × 4", "Long intervals 4 × 6", "Long intervals 4 × 8", "VO₂max 5 × 5", "VO₂max 5 × 5"),
            weeks.dropLast(1).map { it.names()[0] },
        )
        assertEquals(
            listOf("Sweet spot 3 × 8", "Sweet spot 3 × 10", "Sweet spot 3 × 12", "Sweet spot 2 × 20", "Threshold 2 × 18"),
            weeks.dropLast(1).map { it.names()[2] },
        )
        assertEquals(listOf("Long intervals 3 × 4", "Endurance 30", "Endurance 30"), weeks.last().names())
    }

    @Test
    fun `with more than an hour the hard rides end in the longest over-unders`() {
        val weeks = weeks(settings.copy(ridesPerWeek = 3, minutesPerRide = 75), weeks = 6)

        assertEquals("Over-unders 4 × 9", weeks.dropLast(1).last().names()[2])
    }

    @Test
    fun `with little time the step to more intensity comes sooner`() {
        val weeks = weeks(settings.copy(ridesPerWeek = 1, minutesPerRide = 45), weeks = 5)

        assertEquals(
            listOf(
                "Long intervals 4 × 4",
                "Long intervals 4 × 6",
                "VO₂max 4 × 4",
                "VO₂max 4 × 4",
                "Long intervals 3 × 4",
            ),
            weeks.map { it.names().single() },
        )
    }

    @Test
    fun `missed weeks neither move the plan up nor add rides`() {
        val fresh = weeks().first()

        val afterThreeMissedWeeks = weeks(today = day(3))[3]

        assertEquals(fresh.names(), afterThreeMissedWeeks.names())
        assertTrue(afterThreeMissedWeeks.slots.none { it.isDone })
    }

    @Test
    fun `only weeks with riding move the plan up, hard rides only after a hard one`() {
        val rides = listOf(hard(0), easy(1))
        val steps = weeks().map { it.names() }

        val after = weeks(rides = rides, today = day(2))[2].names()

        assertEquals(steps[2][0], weeks(rides = listOf(hard(0), hard(1)), today = day(2))[2].names()[0])
        assertEquals(steps[1][0], after[0])
        assertEquals(steps[2][1], after[1])
    }

    @Test
    fun `each week without rides takes the plan one step back, not below the first`() {
        val once = settings.copy(ridesPerWeek = 1)
        fun current(week: Int, vararg rides: PastRide) =
            weeks(once, rides.toList(), today = day(week), weeks = 6)[week].names().single()

        assertEquals("Long intervals 4 × 8", current(2, hard(0), hard(1)))
        assertEquals("Long intervals 4 × 6", current(3, hard(0), hard(1)))
        assertEquals("Long intervals 4 × 4", current(4, hard(0), hard(1)))
        assertEquals("Long intervals 4 × 8", current(4, hard(2), hard(3)))
    }

    @Test
    fun `neither a high effort rating nor a short test moves the hard rides up`() {
        val once = settings.copy(ridesPerWeek = 1)
        fun second(ride: PastRide) = weeks(once, listOf(ride), today = day(1))[1].names().single()

        assertEquals("Long intervals 4 × 4", second(easy(0).copy(effort = 9)))
        assertEquals("Long intervals 4 × 4", second(easy(0).copy(isFtpTest = true)))
        assertEquals("Long intervals 4 × 6", second(hard(0)))
    }

    @Test
    fun `changed training settings leave a running plan as it was started`() {
        val started = plan(settings = settings.copy(minutesPerRide = 35))
        val rides = listOf(hard(0))
        val changed = settings.copy(goal = TrainingGoal.FITNESS, ridesPerWeek = 5, minutesPerRide = 90)

        val before = TrainingPlanner.weeks(started, settings.copy(minutesPerRide = 35), rides, day(1))

        assertEquals(before, TrainingPlanner.weeks(started, changed, rides, day(1)))
        assertFalse(started.isBasedOn(changed))
        assertTrue(started.isBasedOn(settings.copy(minutesPerRide = 35)))
    }

    @Test
    fun `medical clearance applies to a running plan at once`() {
        val cleared = settings.copy(needsMedicalClearance = true)

        val weeks = TrainingPlanner.weeks(plan(), cleared, emptyList(), start)

        assertTrue(weeks.flatMap { it.slots }.none { it.kind.isHard })
    }

    @Test
    fun `a ride ticks off the slot of its workout before any other`() {
        val planned = weeks()[0].names()
        fun done(vararg rides: PastRide) = weeks(rides = rides.toList(), today = day(0, 6))[0].slots.map { it.isDone }

        assertEquals(listOf(false, false, true), done(hard(0).copy(title = planned[2])))
        assertEquals(listOf(true, false, true), done(hard(0).copy(title = planned[2]), hard(0, 2)))
        // The same ride title counts once, and an easy ride of a hard workout still ticks it off.
        assertEquals(listOf(true, false, false), done(easy(0).copy(title = planned[0])))
    }

    @Test
    fun `rides tick off the slots of their week only`() {
        val rides = listOf(hard(0), easy(1, 1), easy(1, 6))

        val weeks = weeks(rides = rides, today = day(1, 6))

        assertEquals(listOf(true, false, false), weeks[0].slots.map { it.isDone })
        assertEquals(listOf(false, true, false), weeks[1].slots.map { it.isDone })
        assertTrue(weeks[2].slots.none { it.isDone })
    }

    @Test
    fun `a week starts on the day the plan was started`() {
        assertEquals(0, plan().weekOf(day(0, 6)))
        assertEquals(1, plan().weekOf(day(1)))
        assertEquals(4, plan().weekOf(day(4, 6)))
        assertNull(plan().weekOf(day(5)))
        assertNull(plan().weekOf(start.minusDays(1)))
    }

    private fun advise(vararg rides: PastRide, today: LocalDate, condition: Condition? = null) =
        TrainingAdvisor.advise(settings, rides.toList(), condition, today, plan())

    @Test
    fun `today follows the plan and keeps the safety rules`() {
        val planned = weeks()[0].names()

        fun names(advice: Advice) = advice.today.reason to advice.workout?.name

        assertEquals(Reason.NEXT_IN_WEEK to planned[0], names(advise(today = start)))
        assertEquals(Reason.ILL to null, names(advise(today = start, condition = Condition.ILL)))
        assertEquals(Reason.TIRED to "Recovery spin", names(advise(today = start, condition = Condition.TIRED)))
        assertEquals(Reason.ALREADY_RIDDEN to null, names(advise(hard(0), today = start)))
        assertEquals(Reason.AFTER_HARD_DAY to planned[1], names(advise(hard(0), today = day(0, 1))))
        assertEquals(Reason.HARD_ENOUGH to planned[1], names(advise(hard(0), hard(0, 2), today = day(0, 4))))
        assertEquals(Reason.NEXT_IN_WEEK to planned[2], names(advise(hard(0), easy(0, 2), today = day(0, 4))))
    }

    @Test
    fun `nothing is left once the planned rides are done`() {
        val once = settings.copy(ridesPerWeek = 1)

        val advice = TrainingAdvisor.advise(once, listOf(hard(0)), null, day(0, 4), plan(settings = once))

        assertEquals(Reason.WEEK_DONE, advice.today.reason)
    }

    @Test
    fun `after a break today is easy and the plan has stepped back`() {
        val advice = advise(hard(0), today = day(3))

        assertEquals(Reason.AFTER_BREAK, advice.today.reason)
        assertEquals(WorkoutKind.ENDURANCE, advice.today.kind)
        assertEquals("Long intervals 4 × 4", assertNotNull(advice.planWeek).names()[0])
    }

    @Test
    fun `medical clearance overrides the plan`() {
        val cleared = settings.copy(needsMedicalClearance = true)

        val advice = TrainingAdvisor.advise(cleared, emptyList(), null, start, plan())

        assertEquals(Reason.MEDICAL_CLEARANCE, advice.today.reason)
        assertEquals(WorkoutKind.ENDURANCE, advice.today.kind)
    }

    @Test
    fun `before and after the plan there is the usual week`() {
        val usual = TrainingAdvisor.advise(settings, emptyList(), null, day(5))

        val advice = advise(today = day(5))

        assertNull(advice.planWeek)
        assertEquals(usual, advice)
        assertNull(advise(today = start.minusDays(1)).planWeek)
    }
}

/** Kinds that one slot moves through as the plan builds up. */
private val WorkoutKind.track: WorkoutKind
    get() = when (this) {
        WorkoutKind.VO2_MAX -> WorkoutKind.LONG_INTERVALS
        WorkoutKind.THRESHOLD -> WorkoutKind.SWEET_SPOT
        else -> this
    }

private val Workout.peak: Double
    get() = steps.maxOf { (it.target as? StepTarget.FtpPercent)?.let { target -> maxOf(target.start, target.end) } ?: 0.0 }

private fun PlanWeek.duration() = slots.fold(Duration.ZERO) { total, slot -> total + slot.workout.duration }
