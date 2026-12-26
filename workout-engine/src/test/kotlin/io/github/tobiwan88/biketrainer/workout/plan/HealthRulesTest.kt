package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Activity
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RestingHeartRate
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TimeSpan
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.workout.plan.TrainingAdvisor.demand
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class HealthRulesTest {
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)
    private val thursday = LocalDate.of(2027, 1, 7)

    private fun activity(daysAgo: Long, minutes: Int, isRide: Boolean = false, isGentle: Boolean = false) =
        Activity(thursday.minusDays(daysAgo), TimeSpan(0, minutes * 60_000L), isRide, isGentle)

    private fun advise(
        health: HealthData?,
        rides: List<PastRide> = emptyList(),
        condition: Condition? = null,
        settings: RiderSettings = this.settings,
        plan: TrainingPlan? = null,
    ) = TrainingAdvisor.advise(settings, rides, condition, thursday, plan, health)

    private fun today(vararg activities: Activity, sleep: Int? = null, heartRate: RestingHeartRate? = null) =
        advise(HealthData(activities.toList(), sleep?.minutes, heartRate)).today

    private val hard = Suggestion(WorkoutKind.LONG_INTERVALS, Reason.NEXT_IN_WEEK)

    @Test
    fun `nothing in Health Connect changes nothing`() {
        assertEquals(advise(null), advise(HealthData()))
    }

    @Test
    fun `short sleep and a raised resting heart rate mean nothing hard`() {
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.SHORT_SLEEP), today(sleep = 359))
        assertEquals(hard, today(sleep = 360))
        assertEquals(
            Suggestion(WorkoutKind.ENDURANCE, Reason.RAISED_HEART_RATE),
            today(heartRate = RestingHeartRate(bpm = 57, usualBpm = 50)),
        )
        assertEquals(hard, today(heartRate = RestingHeartRate(bpm = 56, usualBpm = 50)))
    }

    @Test
    fun `an hour of exercise counts like a hard ride, unless it was gentle`() {
        assertEquals(Suggestion(null, Reason.EXERCISED_TODAY), today(activity(0, 60)))
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.AFTER_LONG_ACTIVITY), today(activity(1, 60)))
        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.ACTIVE_ENOUGH), today(activity(3, 90), activity(5, 75)))
        assertEquals(hard, today(activity(1, 59)))
        assertEquals(hard, today(activity(1, 180, isGentle = true)))
        assertEquals(hard, today(activity(7, 120)))
    }

    @Test
    fun `an outside ride of half an hour counts in the week, a shorter one does not`() {
        assertEquals(Suggestion(null, Reason.EXERCISED_TODAY), today(activity(0, 30, isRide = true)))
        assertEquals(hard, today(activity(0, 29, isRide = true)))

        val advice = advise(HealthData(listOf(activity(2, 45, isRide = true))))

        assertTrue(advice.hasOutsideRides)
        assertEquals(listOf(WorkoutKind.ENDURANCE), advice.week.filter { it.isDone }.map { it.kind })
        assertEquals(hard, advice.today)
    }

    @Test
    fun `the reason fits the week that outside rides ticked off`() {
        val once = settings.copy(goal = TrainingGoal.FITNESS, ridesPerWeek = 1)
        assertEquals(Reason.NEXT_IN_WEEK, advise(null, settings = once).today.reason)

        val advice = advise(HealthData(listOf(activity(2, 45, isRide = true))), settings = once)

        assertEquals(Suggestion(WorkoutKind.ENDURANCE, Reason.WEEK_DONE), advice.today)
    }

    @Test
    fun `how the rider feels is left as it is`() {
        val health = HealthData(listOf(activity(0, 120)), lastNightSleep = 3.hours)

        listOf(Condition.ILL, Condition.TIRED).forEach {
            assertEquals(advise(null, condition = it).today, advise(health, condition = it).today)
        }
    }

    @Test
    fun `it holds back even where the suggestion was easy already`() {
        val medical = settings.copy(needsMedicalClearance = true)
        val advice = advise(HealthData(lastNightSleep = 4.hours), settings = medical)

        assertEquals(Reason.MEDICAL_CLEARANCE, advice.today.reason)
        assertTrue(advice.isHeldBack)
        assertFalse(advise(HealthData(), settings = medical).isHeldBack)
    }

    @Test
    fun `an outside ride does not move a plan up`() {
        val plan = TrainingPlan.of(settings, thursday.minusDays(14), 5)
        val outside = HealthData(listOf(activity(10, 120, isRide = true), activity(3, 120, isRide = true)))

        val without = advise(null, plan = plan).week.map { it.workout }

        assertEquals(without, advise(outside, plan = plan).week.map { it.workout })
    }

    @Test
    fun `it never asks more of the rider than without Health Connect`() {
        val random = Random(7)
        repeat(5_000) {
            val settings = settings.copy(
                goal = TrainingGoal.entries.random(random),
                ridesPerWeek = random.nextInt(1, 8),
                needsMedicalClearance = random.nextInt(5) == 0,
            )
            val rides = List(random.nextInt(4)) {
                PastRide(thursday.minusDays(random.nextLong(20)), hardSeconds = if (random.nextBoolean()) 900 else 0)
            }
            val condition = (Condition.entries + null).random(random)
            val plan = TrainingPlan.of(settings, thursday.minusDays(random.nextLong(30)), 5).takeIf { random.nextBoolean() }
            val health = HealthData(
                List(random.nextInt(6)) {
                    activity(random.nextLong(20), random.nextInt(10, 180), random.nextBoolean(), random.nextInt(4) == 0)
                },
                random.nextInt(2, 10).hours.takeIf { random.nextBoolean() },
                RestingHeartRate(random.nextInt(40, 70), 52).takeIf { random.nextBoolean() },
            )

            val without = advise(null, rides, condition, settings, plan).today
            val with = advise(health, rides, condition, settings, plan).today

            assertTrue(with.demand <= without.demand, "$with asks more than $without with $health and $rides")
        }
    }
}
