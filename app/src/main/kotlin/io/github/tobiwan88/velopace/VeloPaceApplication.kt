package io.github.tobiwan88.velopace

import android.app.Application
import io.github.tobiwan88.velopace.ride.RideController
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.session.keepStatsUpToDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VeloPaceApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var database: TrainingDatabase
        private set
    lateinit var rideController: RideController
        private set

    override fun onCreate() {
        super.onCreate()
        database = TrainingDatabase.open(this)
        rideController = RideController(this, database.sessions(), scope)
        scope.launch { database.sessions().keepStatsUpToDate() }
    }
}
