package io.github.tobiwan88.biketrainer.storage.settings

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** How the rider felt on a day. */
@Entity(tableName = "check_ins")
data class CheckInEntity(
    @PrimaryKey @ColumnInfo("epoch_day") val epochDay: Long,
    val condition: String,
)

@Dao
interface CheckInDao {
    @Query("SELECT * FROM check_ins WHERE epoch_day = :epochDay")
    fun observe(epochDay: Long): Flow<CheckInEntity?>

    @Query("SELECT MAX(epoch_day) FROM check_ins WHERE condition = 'ILL'")
    fun observeLastIllDay(): Flow<Long?>

    @Upsert
    suspend fun save(checkIn: CheckInEntity)
}
