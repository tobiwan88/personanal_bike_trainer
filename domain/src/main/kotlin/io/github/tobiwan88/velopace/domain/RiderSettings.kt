package io.github.tobiwan88.velopace.domain

import kotlin.math.roundToInt

data class RiderSettings(
    val ftpWatts: Int,
    val weightKg: Double,
    val trainerDifficultyPercent: Int = 50,
    val gradeSmoothingMeters: Double = 40.0,
    val maxGradePercent: Double? = null,
    val goal: TrainingGoal = DEFAULT_GOAL,
    val ridesPerWeek: Int = DEFAULT_RIDES_PER_WEEK,
    val minutesPerRide: Int = DEFAULT_MINUTES_PER_RIDE,
    /** Known heart, metabolic or kidney disease, or symptoms: no hard workouts are suggested. */
    val needsMedicalClearance: Boolean = false,
    /** Beeps count down to each new step of a workout. */
    val intervalSounds: Boolean = true,
    /** Loads a map behind routes. Its server then learns which area they are in. */
    val onlineMap: Boolean = false,
    /** Shaded hills and a tilted view on that map. A second server then learns which area a route is in. */
    val topoMap: Boolean = false,
    /** Minutes of riding between two reminders to drink, 0 for none. */
    val drinkReminderMinutes: Int = 15,
    /** One reminder per ride to turn the fan on. */
    val fanReminder: Boolean = true,
    /** A beep with every reminder and notice. */
    val reminderSounds: Boolean = false,
    /** Optional, like [birthYear]. Both only serve the notice about a very high heart rate. */
    val maxHeartRateBpm: Int? = null,
    val birthYear: Int? = null,
) {
    init {
        requireInput(ftpWatts in FTP_RANGE_WATTS, Problem.FTP_OUT_OF_RANGE) { "FTP must be between 50 and 600 W" }
        requireInput(weightKg in WEIGHT_RANGE_KG, Problem.WEIGHT_OUT_OF_RANGE) { "Weight must be between 30 and 250 kg" }
        requireInput(trainerDifficultyPercent in 0..100, Problem.DIFFICULTY_OUT_OF_RANGE) { "Trainer difficulty must be between 0 and 100 %" }
        requireInput(gradeSmoothingMeters in 1.0..500.0, Problem.SMOOTHING_OUT_OF_RANGE) { "Grade smoothing must be between 1 and 500 m" }
        requireInput(maxGradePercent == null || maxGradePercent in 0.0..40.0, Problem.MAX_GRADE_OUT_OF_RANGE) { "Maximum grade must be between 0 and 40 %" }
        requireInput(ridesPerWeek in RIDES_PER_WEEK_RANGE, Problem.RIDES_PER_WEEK_OUT_OF_RANGE) { "Rides per week must be between 1 and 7" }
        requireInput(minutesPerRide in MINUTES_PER_RIDE_RANGE, Problem.MINUTES_PER_RIDE_OUT_OF_RANGE) { "Minutes per ride must be between 20 and 180" }
        requireInput(maxHeartRateBpm == null || maxHeartRateBpm in MAX_HEART_RATE_RANGE, Problem.MAX_HEART_RATE_OUT_OF_RANGE) { "Maximum heart rate must be between 100 and 230 bpm" }
    }

    /** The rider's own value, else an estimate from their age (Tanaka 2001), else unknown. */
    fun maxHeartRate(year: Int): Int? =
        maxHeartRateBpm ?: birthYear?.let { (208 - 0.7 * (year - it)).roundToInt() }

    companion object {
        val FTP_RANGE_WATTS = 50..600
        val WEIGHT_RANGE_KG = 30.0..250.0
        val RIDES_PER_WEEK_RANGE = 1..7
        val MINUTES_PER_RIDE_RANGE = 20..180
        val DRINK_REMINDER_CHOICES = listOf(0, 10, 15, 20)
        val MAX_HEART_RATE_RANGE = 100..230
        val AGE_RANGE = 10..100

        /** Assumed for a rider who skips the question. */
        const val DEFAULT_WEIGHT_KG = 75.0
        val DEFAULT_GOAL = TrainingGoal.FTP
        const val DEFAULT_RIDES_PER_WEEK = 3
        const val DEFAULT_MINUTES_PER_RIDE = 45

        /** For a rider who does not know their FTP: twice the weight, low on purpose. */
        fun carefulFtpWatts(weightKg: Double): Int = (weightKg * 2).roundToInt().coerceIn(FTP_RANGE_WATTS)
    }
}
