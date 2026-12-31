package io.github.tobiwan88.velopace.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class TrainingInsightsTest {
    private val today = LocalDate.of(2026, 12, 31)

    private fun ride(daysAgo: Long, watts: Int = 200, load: Int? = 100) =
        RideRecord(0, today.minusDays(daysAgo), "Ride", 60.minutes, mapOf(5.minutes to watts), trainingLoad = load)

    @Test
    fun `daily totals include imported rides and decay over rest days`() {
        val records = listOf(ride(0), ride(0).copy(isImported = true), ride(1, load = null), ride(-1), ride(180))
        val now = trainingBalance(records, today)
        assertEquals(TrainingBalance(5, 29, 2, 3, false), now)
        assertEquals(-24, now.form)
        assertFalse(now.highFatigue)
        assertEquals(10, trainingBalance(listOf(ride(7, load = 200)), today).fatigue)
    }

    @Test
    fun `recent overload only affects established history`() {
        val rides = listOf(0L, 1, 2, 7, 12, 41).map { ride(it) }
        assertTrue(trainingBalance(rides, today).highFatigue)
        assertFalse(trainingBalance(rides.dropLast(1), today).highFatigue)
        assertFalse(trainingBalance(rides, today.plusWeeks(3)).highFatigue)
    }

    @Test
    fun `weekly report separates Monday and counts only measured hard time`() {
        val workout = WorkoutOutcome(100, 10.minutes, 8.minutes)
        val rides = listOf(ride(3, 240).copy(outcome = workout), ride(4, 220), ride(-1, 500))
        val result = TrainingInsights.of(rides, today)
        assertEquals(1, result.current.rides)
        assertEquals(60L, result.current.minutes)
        assertEquals(80, result.current.completion)
        assertEquals(20, result.current.improvement?.difference)
        assertNull(result.previous.completion)
        assertNull(result.focus)
    }

    @Test
    fun `profile uses adjacent six week blocks and excludes future data`() {
        val rides = listOf(ride(41, 230), ride(42, 250), ride(84, 300), ride(-1, 400))
        val result = TrainingInsights.of(rides, today)
        assertEquals(-20, result.focus?.difference)
        assertEquals(230, result.profile.single().watts)
        assertNull(TrainingInsights.of(emptyList(), today).current.load)
    }
}
