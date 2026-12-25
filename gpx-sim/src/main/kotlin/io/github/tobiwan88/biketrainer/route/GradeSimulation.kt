package io.github.tobiwan88.biketrainer.route

import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.TrainerLoad

data class GradeSettings(
    val difficultyPercent: Int = 50,
    val smoothingMeters: Double = 40.0,
    val maxGradePercent: Double? = null,
) {
    init {
        require(difficultyPercent in 0..100)
        require(smoothingMeters > 0)
        require(maxGradePercent == null || maxGradePercent >= 0)
    }

    /** What the trainer is asked for on a road of this grade. */
    fun loadFor(gradePercent: Double): TrainerLoad.RoadGrade {
        val scaled = gradePercent * difficultyPercent / 100
        val limited = maxGradePercent?.let { scaled.coerceIn(-it, it) } ?: scaled
        return TrainerLoad.RoadGrade(limited)
    }
}

class GradeSimulation(private val route: Route, private val settings: GradeSettings = GradeSettings()) {
    fun loadAt(distanceMeters: Double) = settings.loadFor(smoothedGradeAt(distanceMeters))

    fun smoothedGradeAt(distanceMeters: Double): Double {
        val center = distanceMeters.coerceIn(route.points.first().distanceMeters, route.distanceMeters)
        val from = (center - settings.smoothingMeters / 2).coerceAtLeast(route.points.first().distanceMeters)
        val to = (center + settings.smoothingMeters / 2).coerceAtMost(route.distanceMeters)
        return (route.elevationAt(to) - route.elevationAt(from)) / (to - from) * 100
    }
}
