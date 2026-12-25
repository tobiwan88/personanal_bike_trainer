package io.github.tobiwan88.biketrainer.storage.route

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo("distance_meters") val distanceMeters: Double,
    @ColumnInfo("ascent_meters") val ascentMeters: Double,
    @ColumnInfo("imported_at_ms") val importedAtMs: Long,
)

@Entity(
    tableName = "route_points",
    primaryKeys = ["route_id", "point_index"],
    foreignKeys = [
        ForeignKey(RouteEntity::class, ["id"], ["route_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class RoutePointEntity(
    @ColumnInfo("route_id") val routeId: Long,
    @ColumnInfo("point_index") val pointIndex: Int,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo("distance_meters") val distanceMeters: Double,
    @ColumnInfo("elevation_meters") val elevationMeters: Double,
)
