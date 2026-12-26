package io.github.tobiwan88.velopace.storage.session

import io.github.tobiwan88.velopace.domain.RideEvent
import kotlin.time.Duration.Companion.milliseconds

suspend fun SessionDao.record(sessionId: Long, event: RideEvent) = insert(event.toEntity(sessionId))

private fun RideEvent.toEntity(sessionId: Long) = RideEventEntity(
    sessionId = sessionId,
    recordedAtMs = recordedAtMs,
    riddenMs = ridden?.inWholeMilliseconds,
    type = type,
    reason = reason,
    step = step,
    targetStartPercent = targetStartPercent,
    targetEndPercent = targetEndPercent,
    intensityPercent = intensityPercent,
)

suspend fun SessionDao.recordedEvents(sessionId: Long): List<RideEvent> = events(sessionId).map {
    RideEvent(
        type = it.type,
        recordedAtMs = it.recordedAtMs,
        ridden = it.riddenMs?.milliseconds,
        reason = it.reason,
        step = it.step,
        targetStartPercent = it.targetStartPercent,
        targetEndPercent = it.targetEndPercent,
        intensityPercent = it.intensityPercent,
    )
}
