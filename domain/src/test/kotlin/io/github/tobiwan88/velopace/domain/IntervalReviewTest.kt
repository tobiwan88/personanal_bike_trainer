package io.github.tobiwan88.velopace.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class IntervalReviewTest {
    @Test
    fun `step boundaries handle skips missing data and intensity changes`() {
        val samples = listOf(RideSample(0, 500), RideSample(1, 0, 150), RideSample(2, 200, 160), RideSample(3, 110))
        val events = listOf(
            RideEvent(RideEventType.STEP_STARTED, 1, step = 1),
            RideEvent(RideEventType.STEP_STARTED, 3, step = 2),
            RideEvent(RideEventType.STEP_SKIPPED, 3, step = 2),
            RideEvent(RideEventType.STEP_STARTED, 3, step = 3),
        )
        assertEquals(
            listOf(IntervalReview(1, 155, 100, false), IntervalReview(2, null, null, true), IntervalReview(3, null, 110, false)),
            intervalReviews(samples, events),
        )
        assertEquals(emptyList(), intervalReviews(samples, emptyList()))
    }
}
