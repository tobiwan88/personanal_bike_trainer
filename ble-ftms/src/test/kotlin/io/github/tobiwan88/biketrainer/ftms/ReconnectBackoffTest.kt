package io.github.tobiwan88.biketrainer.ftms

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class ReconnectBackoffTest {
    @Test
    fun `delay doubles up to the maximum`() {
        val backoff = ReconnectBackoff()
        val delays = generateSequence(backoff.after(null)) { backoff.after(it) }.take(6).toList()

        assertEquals(listOf(1, 2, 4, 8, 8, 8).map { it.seconds }, delays)
    }
}
