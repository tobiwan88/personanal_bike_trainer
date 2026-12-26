package io.github.tobiwan88.velopace.storage.route

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Insert
    suspend fun insert(route: RouteEntity): Long

    @Insert
    suspend fun insertPoints(points: List<RoutePointEntity>)

    @Transaction
    suspend fun insertWithPoints(route: RouteEntity, points: List<RoutePointEntity>): Long {
        val routeId = insert(route)
        insertPoints(points.map { it.copy(routeId = routeId) })
        return routeId
    }

    @Query("SELECT * FROM routes ORDER BY name")
    fun observeAll(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id = :routeId")
    suspend fun find(routeId: Long): RouteEntity?

    @Query("SELECT * FROM route_points WHERE route_id = :routeId ORDER BY point_index")
    suspend fun points(routeId: Long): List<RoutePointEntity>

    /** About [count] points spread evenly over the route, its first and last included. */
    @Query(
        "SELECT * FROM route_points WHERE route_id = :routeId AND (" +
            "point_index % ((SELECT MAX(point_index) + 1 FROM route_points WHERE route_id = :routeId) / :count + 1) = 0 " +
            "OR point_index = (SELECT MAX(point_index) FROM route_points WHERE route_id = :routeId)" +
            ") ORDER BY point_index",
    )
    suspend fun outlinePoints(routeId: Long, count: Int): List<RoutePointEntity>

    @Query("DELETE FROM routes WHERE id = :routeId")
    suspend fun delete(routeId: Long)
}
