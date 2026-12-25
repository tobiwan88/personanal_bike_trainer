package io.github.tobiwan88.biketrainer.storage.settings

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RiderSettingsDao {
    @Query("SELECT * FROM rider_settings")
    fun observe(): Flow<RiderSettingsEntity?>

    @Upsert
    suspend fun save(settings: RiderSettingsEntity)

    /** Saves the settings and notes a changed FTP in its history. */
    @Transaction
    suspend fun save(settings: RiderSettingsEntity, epochDay: Long) {
        save(settings)
        forgetFtpChange(epochDay)
        if (ftpBefore(epochDay) != settings.ftpWatts) save(FtpChangeEntity(epochDay, settings.ftpWatts))
    }

    @Query("SELECT * FROM ftp_history ORDER BY epoch_day")
    fun observeFtpChanges(): Flow<List<FtpChangeEntity>>

    @Query("SELECT ftp_watts FROM ftp_history WHERE epoch_day < :epochDay ORDER BY epoch_day DESC LIMIT 1")
    suspend fun ftpBefore(epochDay: Long): Int?

    @Query("DELETE FROM ftp_history WHERE epoch_day = :epochDay")
    suspend fun forgetFtpChange(epochDay: Long)

    @Upsert
    suspend fun save(change: FtpChangeEntity)
}
