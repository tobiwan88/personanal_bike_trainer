package io.github.tobiwan88.velopace.storage

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import io.github.tobiwan88.velopace.storage.adaptation.AdaptationDao
import io.github.tobiwan88.velopace.storage.adaptation.AdaptationEntity
import io.github.tobiwan88.velopace.storage.adaptation.AnsweredProposalEntity
import io.github.tobiwan88.velopace.storage.adaptation.RecomputeRideStats
import io.github.tobiwan88.velopace.storage.backup.StagedRestore
import io.github.tobiwan88.velopace.storage.plan.CalendarEntity
import io.github.tobiwan88.velopace.storage.plan.CompletePlanAndStats
import io.github.tobiwan88.velopace.storage.plan.TrainingPlanDao
import io.github.tobiwan88.velopace.storage.plan.TrainingPlanEntity
import io.github.tobiwan88.velopace.storage.route.RouteDao
import io.github.tobiwan88.velopace.storage.route.RouteEntity
import io.github.tobiwan88.velopace.storage.route.RoutePointEntity
import io.github.tobiwan88.velopace.storage.session.BestEffortEntity
import io.github.tobiwan88.velopace.storage.session.RideEventEntity
import io.github.tobiwan88.velopace.storage.session.RideStatsEntity
import io.github.tobiwan88.velopace.storage.session.SampleEntity
import io.github.tobiwan88.velopace.storage.session.SessionDao
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.WorkoutOutcomeEntity
import io.github.tobiwan88.velopace.storage.settings.CheckInDao
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.FtpChangeEntity
import io.github.tobiwan88.velopace.storage.settings.RiderSettingsDao
import io.github.tobiwan88.velopace.storage.settings.RiderSettingsEntity
import io.github.tobiwan88.velopace.storage.settings.SeedFtpHistory
import io.github.tobiwan88.velopace.storage.workout.WorkoutDao
import io.github.tobiwan88.velopace.storage.workout.WorkoutEntity
import io.github.tobiwan88.velopace.storage.workout.WorkoutStepEntity

@Database(
    version = TrainingDatabase.SCHEMA_VERSION,
    entities = [
        SessionEntity::class,
        SampleEntity::class,
        RideEventEntity::class,
        WorkoutEntity::class,
        WorkoutStepEntity::class,
        RouteEntity::class,
        RoutePointEntity::class,
        RiderSettingsEntity::class,
        CheckInEntity::class,
        RideStatsEntity::class,
        BestEffortEntity::class,
        FtpChangeEntity::class,
        TrainingPlanEntity::class,
        CalendarEntity::class,
        WorkoutOutcomeEntity::class,
        AdaptationEntity::class,
        AnsweredProposalEntity::class,
    ],
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = SeedFtpHistory::class),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8, spec = CompletePlanAndStats::class),
        AutoMigration(from = 8, to = 9, spec = RecomputeRideStats::class),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17, spec = RecomputeRideStats::class),
    ],
)
abstract class TrainingDatabase : RoomDatabase() {
    abstract fun sessions(): SessionDao
    abstract fun workouts(): WorkoutDao
    abstract fun routes(): RouteDao
    abstract fun riderSettings(): RiderSettingsDao
    abstract fun checkIns(): CheckInDao
    abstract fun trainingPlan(): TrainingPlanDao
    abstract fun adaptation(): AdaptationDao

    companion object {
        const val SCHEMA_VERSION = 17
        private const val FILE_NAME = "training.db"

        fun open(context: Context): TrainingDatabase {
            StagedRestore(context).applyTo(context.getDatabasePath(FILE_NAME))
            return builder(context, FILE_NAME).build()
        }

        internal fun builder(context: Context, fileName: String, driver: SQLiteDriver = AndroidSQLiteDriver()) =
            Room.databaseBuilder<TrainingDatabase>(context, fileName).setDriver(driver)
    }
}
