package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.RiderSettings
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class TrainingCalendarTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private val settings = RiderSettings(230, 70.0, minutesPerRide = 60)

    private fun advice(calendar: TrainingCalendar, day: LocalDate = monday, condition: Condition? = null, tired: Boolean = false) =
        TrainingAdvisor.advise(settings, emptyList(), condition, day, calendar = calendar, highFatigue = tired)

    @Test
    fun overrideOnlyAppliesToday() {
        val calendar = TrainingCalendar(mapOf(DayOfWeek.MONDAY to 0))
        assertNull(advice(calendar).workout)
        val changed = calendar.copy(overrideDate = monday, overrideMinutes = 20)
        assertEquals(20.minutes, advice(changed).workout?.duration)
        assertNull(advice(changed, monday.plusWeeks(1)).workout)
        assertNull(advice(changed, condition = Condition.ILL).workout)
    }

    @Test
    fun hillyRouteChangesTheFocusAndTapers() {
        val goal = RideEventGoal.fromRoute(monday.plusWeeks(5), "Pass", 80000.0, 1600.0)
        val calendar = TrainingCalendar(event = goal)
        assertEquals(EventFocus.CLIMB, goal.focus)
        assertEquals(WorkoutKind.SWEET_SPOT, advice(calendar).today.kind)
        assertEquals(WorkoutKind.THRESHOLD, advice(calendar, monday.plusWeeks(3)).today.kind)
        val taper = advice(calendar, monday.plusWeeks(4))
        assertTrue(taper.week.all { !it.kind.isHard && it.workout.duration <= 30.minutes })
        assertTrue(taper.isHeldBack)
        assertEquals(Reason.EVENT_DAY, advice(calendar, goal.date).today.reason)
    }

    @Test
    fun missedDaysMoveForwardAndTodayCanReplaceAnEarlierPreference() {
        val goal = RideEventGoal(monday.plusWeeks(6), EventFocus.RACE)
        val calendar = TrainingCalendar(event = goal)
        val thursday = monday.plusDays(3)
        val late = advice(calendar, thursday)
        assertTrue(late.week.all { requireNotNull(it.date) >= thursday })
        assertEquals(3, late.week.size)
        assertEquals(monday.plusDays(6), late.week.last().date)
        val full = calendar.copy(availability = DayOfWeek.entries.associateWith { 60 }, overrideDate = thursday, overrideMinutes = 20)
        assertEquals(20.minutes, advice(full, thursday).workout?.duration)
    }

    @Test
    fun tiredRidersKeepUnscheduledDaysFree() {
        val calendar = TrainingCalendar(mapOf(DayOfWeek.TUESDAY to 45, DayOfWeek.THURSDAY to 45, DayOfWeek.SUNDAY to 90))
        assertNull(advice(calendar, condition = Condition.TIRED).workout)
    }

    @Test
    fun fatigueCanOnlyEaseTraining() {
        val calendar = TrainingCalendar()
        val easy = advice(calendar, tired = true)
        assertTrue(easy.isHeldBack)
        assertEquals(Reason.FATIGUE, easy.today.reason)
        assertEquals(WorkoutKind.RECOVERY, easy.today.kind)
        assertNull(advice(calendar, condition = Condition.ILL, tired = true).workout)
    }
}
