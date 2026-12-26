package io.github.tobiwan88.biketrainer.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthDataTest {
    private fun activity(startMinute: Long, minutes: Long, isRide: Boolean = true) = Activity(
        LocalDate.of(2027, 1, 7),
        TimeSpan(startMinute * 60_000, (startMinute + minutes) * 60_000),
        isRide,
    )

    private fun own(startMinute: Long, minutes: Long) = activity(startMinute, minutes).span

    private fun kept(ownRides: List<TimeSpan>, vararg activities: Activity) =
        HealthData(activities.toList()).withoutDuplicates(ownRides).activities

    @Test
    fun `a ride recorded or imported here is not counted again`() {
        assertEquals(emptyList(), kept(listOf(own(0, 60)), activity(2, 61)))
        assertEquals(1, kept(listOf(own(0, 60)), activity(45, 60)).size)
        assertEquals(1, kept(listOf(own(0, 60)), activity(120, 60)).size)
    }

    @Test
    fun `the same activity from two apps counts once, the ride before the walk`() {
        val ride = activity(0, 60)

        assertEquals(listOf(ride), kept(emptyList(), activity(1, 62, isRide = false), ride))
    }

    @Test
    fun `an activity goes only if known time covers more than half of it`() {
        val long = activity(0, 180, isRide = false)

        assertEquals(listOf(long), kept(listOf(own(0, 60)), long))
        assertEquals(emptyList(), kept(listOf(own(0, 60), own(100, 40)), long))
        // Time known twice is counted once.
        assertEquals(listOf(long), kept(listOf(own(0, 60), own(0, 60)), long))
    }

    @Test
    fun `a long walk does not swallow a shorter run`() {
        val walk = activity(0, 180, isRide = false).copy(isGentle = true)
        val run = activity(30, 70, isRide = false)

        assertEquals(listOf(run, walk), kept(emptyList(), walk, run))
    }

    @Test
    fun `activities after each other all count`() {
        assertEquals(2, kept(emptyList(), activity(0, 30), activity(30, 30)).size)
    }
}
