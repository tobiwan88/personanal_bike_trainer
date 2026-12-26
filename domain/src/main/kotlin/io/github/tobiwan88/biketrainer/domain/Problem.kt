package io.github.tobiwan88.biketrainer.domain

/** What the rider has to be told, so that the app can say it in their language. */
enum class Problem {
    FILE_WITHOUT_NAME,
    FILE_UNREADABLE,
    FILE_UNWRITABLE,
    FILE_TYPE_UNSUPPORTED,
    FIT_NOT_FIT,
    FIT_CUT_OFF,
    FIT_DAMAGED,
    FIT_TOO_LARGE,
    FIT_NOT_AN_ACTIVITY,
    FIT_NOT_A_BIKE_RIDE,
    FIT_NO_DATA,
    FIT_TOO_MANY_SESSIONS,
    FIT_TOO_MANY_PAUSES,
    FIT_TOO_LONG,
    FIT_IMPOSSIBLE_TIMES,
    RIDE_IN_FUTURE,
    NOTHING_TO_EXPORT,
    GPX_INVALID,
    GPX_WITHOUT_ELEVATION,
    GPX_POINT_INCOMPLETE,
    ROUTE_TOO_SHORT,
    ROUTE_UNORDERED,
    ZWO_INVALID,
    ZWO_STEP_UNSUPPORTED,
    ZWO_STEP_INCOMPLETE,
    ERG_DATA_INVALID,
    ERG_SECTION_MISSING,
    WORKOUT_EMPTY,
    STEP_WITHOUT_DURATION,
    BACKUP_DAMAGED,
    BACKUP_UNSUPPORTED,
    BACKUP_FOREIGN,
    BLUETOOTH_OFF,
    BLUETOOTH_SCAN_FAILED,
    BLUETOOTH_FAILED,
    FTP_OUT_OF_RANGE,
    WEIGHT_OUT_OF_RANGE,
    DIFFICULTY_OUT_OF_RANGE,
    SMOOTHING_OUT_OF_RANGE,
    MAX_GRADE_OUT_OF_RANGE,
    RIDES_PER_WEEK_OUT_OF_RANGE,
    MINUTES_PER_RIDE_OUT_OF_RANGE,
    MAX_HEART_RATE_OUT_OF_RANGE,
    AGE_OUT_OF_RANGE,
}

/** An exception the rider is told about. Its message is the English wording for logs. */
interface Explained {
    val problem: Problem

    /** What the wording quotes, such as a file name. */
    val detail: Any? get() = null
}

class InputException(
    override val problem: Problem,
    message: String,
    override val detail: Any? = null,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause), Explained

/** Like [require], for what the rider can get wrong. */
inline fun requireInput(isValid: Boolean, problem: Problem, message: () -> String) {
    if (!isValid) throw InputException(problem, message())
}
