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
}

class GradeSimulation(private val route: Route, private val settings: GradeSettings = GradeSettings()) {
    fun loadAt(distanceMeters: Double): TrainerLoad.RoadGrade {
        val scaled = smoothedGradeAt(distanceMeters) * settings.difficultyPercent / 100
        val limited = settings.maxGradePercent?.let { scaled.coerceIn(-it, it) } ?: scaled
        return TrainerLoad.RoadGrade(limited)
    }

    fun smoothedGradeAt(distanceMeters: Double): Double {
        val center = distanceMeters.coerceIn(route.points.first().distanceMeters, route.distanceMeters)
        val from = (center - settings.smoothingMeters / 2).coerceAtLeast(route.points.first().distanceMeters)
        val to = (center + settings.smoothingMeters / 2).coerceAtMost(route.distanceMeters)
        return (elevationAt(to) - elevationAt(from)) / (to - from) * 100
    }

    private fun elevationAt(distanceMeters: Double): Double {
        val match = route.points.binarySearchBy(distanceMeters) { it.distanceMeters }
        if (match >= 0) return route.points[match].elevationMeters
        val next = route.points[-match - 1]
        val previous = route.points[-match - 2]
        val fraction = (distanceMeters - previous.distanceMeters) / (next.distanceMeters - previous.distanceMeters)
        return previous.elevationMeters + (next.elevationMeters - previous.elevationMeters) * fraction
    }
}
