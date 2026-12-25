package io.github.tobiwan88.biketrainer.domain

data class RiderSettings(
    val ftpWatts: Int,
    val weightKg: Double,
    val trainerDifficultyPercent: Int = 50,
    val gradeSmoothingMeters: Double = 40.0,
    val maxGradePercent: Double? = null,
) {
    init {
        require(ftpWatts in 50..600) { "FTP must be between 50 and 600 W" }
        require(weightKg in 30.0..250.0) { "Weight must be between 30 and 250 kg" }
        require(trainerDifficultyPercent in 0..100) { "Trainer difficulty must be between 0 and 100 %" }
        require(gradeSmoothingMeters in 1.0..500.0) { "Grade smoothing must be between 1 and 500 m" }
        require(maxGradePercent == null || maxGradePercent in 0.0..40.0) { "Maximum grade must be between 0 and 40 %" }
    }
}
