package io.github.tobiwan88.biketrainer.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.ui.R

enum class TrainingZone(val color: Color, @StringRes val label: Int) {
    RECOVERY(Color(0xFF8A9099), R.string.zone_recovery),
    ENDURANCE(Color(0xFF4A90D9), R.string.zone_endurance),
    TEMPO(Color(0xFF1FA37A), R.string.zone_tempo),
    THRESHOLD(Color(0xFFC48C10), R.string.zone_threshold),
    VO2MAX(Color(0xFFE0484F), R.string.zone_vo2max);

    companion object {
        fun ofFtpPercent(percent: Double) = when {
            percent <= 55 -> RECOVERY
            percent <= 75 -> ENDURANCE
            percent <= 90 -> TEMPO
            percent <= 105 -> THRESHOLD
            else -> VO2MAX
        }

        /** Percentages of FTP at which the color changes. */
        val boundaries = listOf(55.0, 75.0, 90.0, 105.0)

        fun of(target: StepTarget) = when (target) {
            StepTarget.FreeRide -> RECOVERY
            is StepTarget.FtpPercent -> ofFtpPercent((target.start + target.end) / 2)
        }

        fun ofGradePercent(grade: Double) = when {
            grade < 1 -> RECOVERY
            grade < 4 -> ENDURANCE
            grade < 7 -> TEMPO
            grade < 10 -> THRESHOLD
            else -> VO2MAX
        }
    }
}
