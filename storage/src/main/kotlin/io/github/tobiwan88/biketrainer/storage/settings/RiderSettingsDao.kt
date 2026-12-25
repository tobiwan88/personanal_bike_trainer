package io.github.tobiwan88.biketrainer.storage.settings

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RiderSettingsDao {
    @Query("SELECT * FROM rider_settings")
    fun observe(): Flow<RiderSettingsEntity?>

    @Upsert
    suspend fun save(settings: RiderSettingsEntity)
}
