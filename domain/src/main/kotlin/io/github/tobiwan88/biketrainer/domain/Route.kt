package io.github.tobiwan88.biketrainer.domain

data class Route(val name: String, val points: List<RoutePoint>) {
    init {
        requireInput(points.size >= 2, Problem.ROUTE_TOO_SHORT) { "A route needs at least two points" }
        requireInput(points.zipWithNext().all { (a, b) -> a.distanceMeters < b.distanceMeters }, Problem.ROUTE_UNORDERED) {
            "Route points must be ordered by strictly increasing distance"
        }
    }

    val distanceMeters: Double get() = points.last().distanceMeters
    val ascentMeters: Double get() = ascentMetersAfter(0.0)

    /** The climbing still ahead of a rider at [distanceMeters]. */
    fun ascentMetersAfter(distanceMeters: Double): Double {
        val ahead = points.filter { it.distanceMeters > distanceMeters }.map { it.elevationMeters }
        val here = elevationAt(distanceMeters.coerceIn(points.first().distanceMeters, this.distanceMeters))
        return (listOf(here) + ahead).zipWithNext { a, b -> (b - a).coerceAtLeast(0.0) }.sum()
    }

    fun elevationAt(distanceMeters: Double): Double = pointAt(distanceMeters).elevationMeters

    /** Interpolates between the recorded points; [distanceMeters] must lie on the route. */
    fun pointAt(distanceMeters: Double): RoutePoint {
        val match = points.binarySearchBy(distanceMeters) { it.distanceMeters }
        if (match >= 0) return points[match]
        val next = points[-match - 1]
        val previous = points[-match - 2]
        val fraction = (distanceMeters - previous.distanceMeters) / (next.distanceMeters - previous.distanceMeters)
        fun between(from: Double, to: Double) = from + (to - from) * fraction
        return RoutePoint(
            latitude = between(previous.latitude, next.latitude),
            longitude = between(previous.longitude, next.longitude),
            distanceMeters = distanceMeters,
            elevationMeters = between(previous.elevationMeters, next.elevationMeters),
        )
    }
}

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val elevationMeters: Double,
)
