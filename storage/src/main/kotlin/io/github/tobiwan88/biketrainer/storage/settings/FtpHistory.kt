package io.github.tobiwan88.biketrainer.storage.settings

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** The FTP the rider changed to on a day. Several changes on one day keep the last. */
@Entity(tableName = "ftp_history")
data class FtpChangeEntity(
    @PrimaryKey @ColumnInfo("epoch_day") val epochDay: Long,
    @ColumnInfo("ftp_watts") val ftpWatts: Int,
)

/**
 * Rebuilds the history of before it was kept: recorded rides hold the FTP of their day.
 * Imported ones only hold the FTP at the time of the import.
 */
class SeedFtpHistory : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL(
            "INSERT OR REPLACE INTO ftp_history (epoch_day, ftp_watts) SELECT " +
                "CAST(julianday(date(started_at_ms / 1000, 'unixepoch', 'localtime')) - $JULIAN_EPOCH AS INTEGER), " +
                "ftp_watts FROM sessions WHERE imported = 0 ORDER BY started_at_ms",
        )
        connection.execSQL(
            "INSERT OR REPLACE INTO ftp_history (epoch_day, ftp_watts) SELECT " +
                "CAST(julianday('now', 'localtime', 'start of day') - $JULIAN_EPOCH AS INTEGER), ftp_watts " +
                "FROM rider_settings WHERE ftp_watts IS NOT " +
                "(SELECT ftp_watts FROM ftp_history ORDER BY epoch_day DESC LIMIT 1)",
        )
        connection.execSQL(
            "DELETE FROM ftp_history WHERE ftp_watts = (SELECT earlier.ftp_watts FROM ftp_history AS earlier " +
                "WHERE earlier.epoch_day < ftp_history.epoch_day ORDER BY earlier.epoch_day DESC LIMIT 1)",
        )
    }

    private companion object {
        /** The Julian day of 1970-01-01. */
        const val JULIAN_EPOCH = 2440587.5
    }
}
