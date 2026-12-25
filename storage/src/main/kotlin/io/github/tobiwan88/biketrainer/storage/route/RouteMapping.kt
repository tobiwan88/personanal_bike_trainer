package io.github.tobiwan88.biketrainer.storage.route

import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint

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

suspend fun RouteDao.load(routeId: Long): Route? = find(routeId)?.let { route ->
    Route(route.name, points(routeId).map { RoutePoint(it.latitude, it.longitude, it.distanceMeters, it.elevationMeters) })
}
