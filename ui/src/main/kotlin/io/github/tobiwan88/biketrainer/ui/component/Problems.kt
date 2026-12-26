package io.github.tobiwan88.biketrainer.ui.component

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.tobiwan88.biketrainer.domain.Explained
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.ui.R

/** Something the rider still has to type. */
internal class MissingInput(@StringRes val text: Int) : IllegalArgumentException()

/** What the rider reads about [error]. System errors only come in English, so they read as [otherwise]. */
fun Resources.explain(error: Throwable, @StringRes otherwise: Int): String = when (error) {
    is MissingInput -> getString(error.text)
    is Explained -> error.detail?.let { getString(error.problem.text, it) } ?: getString(error.problem.text)
    else -> getString(otherwise)
}

private val Problem.text: Int
    get() = when (this) {
        Problem.FILE_WITHOUT_NAME -> R.string.problem_file_without_name
        Problem.FILE_UNREADABLE -> R.string.problem_file_unreadable
        Problem.FILE_UNWRITABLE -> R.string.problem_file_unwritable
        Problem.FILE_TYPE_UNSUPPORTED -> R.string.problem_file_type
        Problem.FIT_NOT_FIT -> R.string.problem_fit_not_fit
        Problem.FIT_CUT_OFF -> R.string.problem_fit_cut_off
        Problem.FIT_DAMAGED -> R.string.problem_fit_damaged
        Problem.FIT_TOO_LARGE -> R.string.problem_fit_too_large
        Problem.FIT_NOT_AN_ACTIVITY -> R.string.problem_fit_not_activity
        Problem.FIT_NOT_A_BIKE_RIDE -> R.string.problem_fit_not_bike
        Problem.FIT_NO_DATA -> R.string.problem_fit_no_data
        Problem.FIT_TOO_MANY_SESSIONS -> R.string.problem_fit_sessions
        Problem.FIT_TOO_MANY_PAUSES -> R.string.problem_fit_pauses
        Problem.FIT_TOO_LONG -> R.string.problem_fit_too_long
        Problem.FIT_IMPOSSIBLE_TIMES -> R.string.problem_fit_times
        Problem.RIDE_IN_FUTURE -> R.string.problem_ride_in_future
        Problem.NOTHING_TO_EXPORT -> R.string.problem_nothing_to_export
        Problem.GPX_INVALID -> R.string.problem_gpx_invalid
        Problem.GPX_WITHOUT_ELEVATION -> R.string.problem_gpx_elevation
        Problem.GPX_POINT_INCOMPLETE -> R.string.problem_gpx_point
        Problem.ROUTE_TOO_SHORT -> R.string.problem_route_short
        Problem.ROUTE_UNORDERED -> R.string.problem_route_unordered
        Problem.ZWO_INVALID -> R.string.problem_zwo_invalid
        Problem.ZWO_STEP_UNSUPPORTED -> R.string.problem_zwo_step_unsupported
        Problem.ZWO_STEP_INCOMPLETE -> R.string.problem_zwo_step_incomplete
        Problem.ERG_DATA_INVALID -> R.string.problem_erg_data
        Problem.ERG_SECTION_MISSING -> R.string.problem_erg_section
        Problem.WORKOUT_EMPTY -> R.string.problem_workout_empty
        Problem.STEP_WITHOUT_DURATION -> R.string.problem_step_duration
        Problem.BACKUP_DAMAGED -> R.string.problem_backup_damaged
        Problem.BACKUP_UNSUPPORTED -> R.string.problem_backup_unsupported
        Problem.BACKUP_FOREIGN -> R.string.problem_backup_foreign
        Problem.BLUETOOTH_OFF -> R.string.problem_bluetooth_off
        Problem.BLUETOOTH_SCAN_FAILED -> R.string.problem_bluetooth_scan
        Problem.BLUETOOTH_FAILED -> R.string.problem_bluetooth
        Problem.FTP_OUT_OF_RANGE -> R.string.problem_ftp_range
        Problem.WEIGHT_OUT_OF_RANGE -> R.string.problem_weight_range
        Problem.DIFFICULTY_OUT_OF_RANGE -> R.string.problem_difficulty_range
        Problem.SMOOTHING_OUT_OF_RANGE -> R.string.problem_smoothing_range
        Problem.MAX_GRADE_OUT_OF_RANGE -> R.string.problem_max_grade_range
        Problem.RIDES_PER_WEEK_OUT_OF_RANGE -> R.string.problem_rides_range
        Problem.MINUTES_PER_RIDE_OUT_OF_RANGE -> R.string.problem_minutes_range
        Problem.MAX_HEART_RATE_OUT_OF_RANGE -> R.string.problem_max_heart_rate_range
        Problem.AGE_OUT_OF_RANGE -> R.string.problem_age_range
    }
