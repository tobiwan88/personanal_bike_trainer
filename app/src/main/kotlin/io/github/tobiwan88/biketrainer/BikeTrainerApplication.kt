package io.github.tobiwan88.biketrainer

import android.app.Application
import io.github.tobiwan88.biketrainer.ride.RideController
import io.github.tobiwan88.biketrainer.storage.TrainingDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BikeTrainerApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var database: TrainingDatabase
        private set
    lateinit var rideController: RideController
        private set

    override fun onCreate() {
        super.onCreate()
        database = TrainingDatabase.open(this)
        rideController = RideController(this, database.sessions(), scope)
    }
}
