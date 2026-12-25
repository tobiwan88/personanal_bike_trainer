package io.github.tobiwan88.biketrainer.storage

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.tobiwan88.biketrainer.storage.backup.StagedRestore
import io.github.tobiwan88.biketrainer.storage.route.RouteDao
import io.github.tobiwan88.biketrainer.storage.route.RouteEntity
import io.github.tobiwan88.biketrainer.storage.route.RoutePointEntity
import io.github.tobiwan88.biketrainer.storage.session.SampleEntity
import io.github.tobiwan88.biketrainer.storage.session.SessionDao
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.settings.RiderSettingsDao
import io.github.tobiwan88.biketrainer.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutDao
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutStepEntity

@Database(
    version = TrainingDatabase.SCHEMA_VERSION,
    entities = [
        SessionEntity::class,
        SampleEntity::class,
        WorkoutEntity::class,
        WorkoutStepEntity::class,
        RouteEntity::class,
        RoutePointEntity::class,
        RiderSettingsEntity::class,
    ],
)
abstract class TrainingDatabase : RoomDatabase() {
    abstract fun sessions(): SessionDao
    abstract fun workouts(): WorkoutDao
    abstract fun routes(): RouteDao
    abstract fun riderSettings(): RiderSettingsDao

    companion object {
        const val SCHEMA_VERSION = 1
        private const val FILE_NAME = "training.db"

        fun open(context: Context): TrainingDatabase {
            StagedRestore(context).applyTo(context.getDatabasePath(FILE_NAME))
            return Room.databaseBuilder<TrainingDatabase>(context, FILE_NAME)
                .setDriver(AndroidSQLiteDriver())
                .build()
        }
    }
}
