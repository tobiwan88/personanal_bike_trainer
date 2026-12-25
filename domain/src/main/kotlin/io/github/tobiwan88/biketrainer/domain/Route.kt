package io.github.tobiwan88.biketrainer.domain

data class Route(val name: String, val points: List<RoutePoint>) {
    init {
        require(points.size >= 2) { "A route needs at least two points" }
        require(points.zipWithNext().all { (a, b) -> a.distanceMeters < b.distanceMeters }) {
            "Route points must be ordered by strictly increasing distance"
        }
    }

    val distanceMeters: Double get() = points.last().distanceMeters
    val ascentMeters: Double
        get() = points.zipWithNext { a, b -> (b.elevationMeters - a.elevationMeters).coerceAtLeast(0.0) }.sum()

    fun elevationAt(distanceMeters: Double): Double {
        val match = points.binarySearchBy(distanceMeters) { it.distanceMeters }
        if (match >= 0) return points[match].elevationMeters
        val next = points[-match - 1]
        val previous = points[-match - 2]
        val fraction = (distanceMeters - previous.distanceMeters) / (next.distanceMeters - previous.distanceMeters)
        return previous.elevationMeters + (next.elevationMeters - previous.elevationMeters) * fraction
    }
}

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val elevationMeters: Double,
)
