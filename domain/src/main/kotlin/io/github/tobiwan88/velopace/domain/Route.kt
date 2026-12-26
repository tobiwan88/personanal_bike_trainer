package io.github.tobiwan88.velopace.domain

data class Route(val name: String, val points: List<RoutePoint>) {
    init {
        requireInput(points.size >= 2, Problem.ROUTE_TOO_SHORT) { "A route needs at least two points" }
        requireInput(points.zipWithNext().all { (a, b) -> a.distanceMeters < b.distanceMeters }, Problem.ROUTE_UNORDERED) {
            "Route points must be ordered by strictly increasing distance"
        }
    }

    val distanceMeters: Double get() = points.last().distanceMeters
    val ascentMeters: Double get() = ascentMetersAfter(0.0)

    // Worked out once: a ride asks for these with every step the rider moves.
    val lowestElevationMeters: Double by lazy { points.minOf { it.elevationMeters } }
    val highestElevationMeters: Double by lazy { points.maxOf { it.elevationMeters } }

    /** For every point the climbing from there to the end. */
    private val ascentFrom: DoubleArray by lazy {
        DoubleArray(points.size).also { ascent ->
            for (index in points.lastIndex - 1 downTo 0) {
                val rise = points[index + 1].elevationMeters - points[index].elevationMeters
                ascent[index] = ascent[index + 1] + rise.coerceAtLeast(0.0)
            }
        }
    }

    /** The climbing still ahead of a rider at [distanceMeters]. */
    fun ascentMetersAfter(distanceMeters: Double): Double {
        val next = lastIndexUpTo(distanceMeters) + 1
        if (next == points.size) return 0.0
        val here = elevationAt(distanceMeters.coerceAtLeast(points.first().distanceMeters))
        return (points[next].elevationMeters - here).coerceAtLeast(0.0) + ascentFrom[next]
    }

    /** The last point at or before [distanceMeters], -1 if the route starts after it. */
    fun lastIndexUpTo(distanceMeters: Double): Int {
        val match = points.binarySearchBy(distanceMeters) { it.distanceMeters }
        return if (match >= 0) match else -match - 2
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
