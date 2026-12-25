package io.github.tobiwan88.biketrainer.domain

import kotlin.math.roundToInt

data class RiderSettings(
    val ftpWatts: Int,
    val weightKg: Double,
    val trainerDifficultyPercent: Int = 50,
    val gradeSmoothingMeters: Double = 40.0,
    val maxGradePercent: Double? = null,
    val goal: TrainingGoal = TrainingGoal.FTP,
    val ridesPerWeek: Int = 3,
    val minutesPerRide: Int = 45,
    /** Known heart, metabolic or kidney disease, or symptoms: no hard workouts are suggested. */
    val needsMedicalClearance: Boolean = false,
    /** Beeps count down to each new step of a workout. */
    val intervalSounds: Boolean = true,
    /** Loads a map behind routes. Its server then learns which area they are in. */
    val onlineMap: Boolean = false,
) {
    init {
        require(ftpWatts in FTP_RANGE_WATTS) { "FTP must be between 50 and 600 W" }
        require(weightKg in WEIGHT_RANGE_KG) { "Weight must be between 30 and 250 kg" }
        require(trainerDifficultyPercent in 0..100) { "Trainer difficulty must be between 0 and 100 %" }
        require(gradeSmoothingMeters in 1.0..500.0) { "Grade smoothing must be between 1 and 500 m" }
        require(maxGradePercent == null || maxGradePercent in 0.0..40.0) { "Maximum grade must be between 0 and 40 %" }
        require(ridesPerWeek in RIDES_PER_WEEK_RANGE) { "Rides per week must be between 1 and 7" }
        require(minutesPerRide in MINUTES_PER_RIDE_RANGE) { "Minutes per ride must be between 20 and 180" }
    }

    companion object {
        val FTP_RANGE_WATTS = 50..600
        val WEIGHT_RANGE_KG = 30.0..250.0
        val RIDES_PER_WEEK_RANGE = 1..7
        val MINUTES_PER_RIDE_RANGE = 20..180

        /** Assumed for a rider who skips the question. */
        const val DEFAULT_WEIGHT_KG = 75.0

        /** For a rider who does not know their FTP: twice the weight, low on purpose. */
        fun carefulFtpWatts(weightKg: Double): Int = (weightKg * 2).roundToInt().coerceIn(FTP_RANGE_WATTS)
    }
}
