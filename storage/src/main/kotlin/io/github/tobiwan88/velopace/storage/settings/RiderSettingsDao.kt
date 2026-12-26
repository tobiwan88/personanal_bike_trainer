package io.github.tobiwan88.velopace.storage.settings

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** The settings can only be written together with the FTP history, so the plain upserts stay closed. */
@Dao
abstract class RiderSettingsDao {
    @Query("SELECT * FROM rider_settings")
    abstract fun observe(): Flow<RiderSettingsEntity?>

    @Query("SELECT * FROM rider_settings")
    abstract suspend fun current(): RiderSettingsEntity?

    /** Saves the settings and notes a changed FTP in its history. */
    @Transaction
    open suspend fun save(settings: RiderSettingsEntity, epochDay: Long) {
        upsert(settings)
        forgetFtpChange(epochDay)
        if (ftpBefore(epochDay) != settings.ftpWatts) upsert(FtpChangeEntity(epochDay, settings.ftpWatts))
    }

    @Query("SELECT * FROM ftp_history ORDER BY epoch_day")
    abstract fun observeFtpChanges(): Flow<List<FtpChangeEntity>>

    @Upsert
    protected abstract suspend fun upsert(settings: RiderSettingsEntity)

    @Upsert
    protected abstract suspend fun upsert(change: FtpChangeEntity)

    @Query("SELECT ftp_watts FROM ftp_history WHERE epoch_day < :epochDay ORDER BY epoch_day DESC LIMIT 1")
    protected abstract suspend fun ftpBefore(epochDay: Long): Int?

    @Query("DELETE FROM ftp_history WHERE epoch_day = :epochDay")
    protected abstract suspend fun forgetFtpChange(epochDay: Long)
}
