package io.github.tobiwan88.biketrainer.storage.adaptation

import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Ride stats from before best efforts ignored power spikes are dropped, so that they are computed again. */
class RecomputeRideStats : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("DELETE FROM best_efforts")
        connection.execSQL("DELETE FROM ride_stats")
    }
}
