package io.github.tobiwan88.biketrainer.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class TrainingWeekTest {
    private val thursday = LocalDate.of(2026, 12, 24)

    @Test
    fun `rides add up per week from Monday and weeks without rides stay`() {
        val rides = listOf(
            LocalDate.of(2026, 12, 7) to 30.minutes,
            LocalDate.of(2026, 12, 13) to 20.minutes,
            LocalDate.of(2026, 12, 21) to 45.minutes,
        )

        val weeks = TrainingWeek.upTo(thursday, rides, atLeast = 2)

        assertEquals(listOf(50.minutes, Duration.ZERO, 45.minutes), weeks.map { it.ridingTime })
        assertEquals(LocalDate.of(2026, 12, 7), weeks.first().monday)
    }

    @Test
    fun `without rides the weeks still reach back as far as asked`() {
        val weeks = TrainingWeek.upTo(thursday, emptyList(), atLeast = 12)

        assertEquals(12, weeks.size)
        assertEquals(LocalDate.of(2026, 12, 21), weeks.last().monday)
    }
}
