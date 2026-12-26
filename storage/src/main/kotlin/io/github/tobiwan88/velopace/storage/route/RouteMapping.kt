package io.github.tobiwan88.velopace.storage.route

import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint

suspend fun RouteDao.add(route: Route, importedAtMs: Long): Long = insertWithPoints(
    RouteEntity(
        name = route.name,
        distanceMeters = route.distanceMeters,
        ascentMeters = route.ascentMeters,
        importedAtMs = importedAtMs,
    ),
    route.points.mapIndexed { index, point ->
        RoutePointEntity(0, index, point.latitude, point.longitude, point.distanceMeters, point.elevationMeters)
    },
)

suspend fun RouteDao.load(routeId: Long): Route? = find(routeId)?.let { Route(it.name, loadPoints(routeId)) }

/** Empty if there is no such route. */
suspend fun RouteDao.loadPoints(routeId: Long): List<RoutePoint> = points(routeId).map { it.toRoutePoint() }

/** Enough of the route's shape for a thumbnail. Empty if there is no such route. */
suspend fun RouteDao.loadOutline(routeId: Long, count: Int): List<RoutePoint> =
    outlinePoints(routeId, count).map { it.toRoutePoint() }

private fun RoutePointEntity.toRoutePoint() = RoutePoint(latitude, longitude, distanceMeters, elevationMeters)
