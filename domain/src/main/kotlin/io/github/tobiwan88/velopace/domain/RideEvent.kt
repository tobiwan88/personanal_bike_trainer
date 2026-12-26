package io.github.tobiwan88.velopace.domain

import kotlin.time.Duration

enum class RideEventType {
    TRAINER_LOST,
    TRAINER_BACK,
    STRAP_LOST,
    STRAP_BACK,
    PAUSED,
    RESUMED,
    STEP_STARTED,
    STEP_SKIPPED,
    ERG_ON,
    ERG_OFF,
    INTENSITY_CHANGED,
    TARGET_POWER_UNAVAILABLE,
    ROAD_GRADE_UNAVAILABLE,
    /** No longer recorded. Kept so that rides stored with it can still be read. */
    ROAD_GRADE_AVAILABLE,
    NOT_ENDED_CLEANLY,
    /** The rider stopped an FTP test after riding enough of it, so what follows says nothing about the test. */
    TEST_EFFORT_ENDED,
    ;

    val isAboutHeartRate: Boolean get() = this == STRAP_LOST || this == STRAP_BACK
}

/** Something that happened during a ride and that its samples alone cannot tell. */
data class RideEvent(
    val type: RideEventType,
    val recordedAtMs: Long,
    /** Riding time up to then. Null for what was only found out afterwards. */
    val ridden: Duration? = null,
    /** In the app's own words, which never name a device. */
    val reason: String? = null,
    /** Counts from 1. */
    val step: Int? = null,
    /** Of FTP, before the intensity. Null for a free ride step. */
    val targetStartPercent: Double? = null,
    val targetEndPercent: Double? = null,
    val intensityPercent: Int? = null,
)
