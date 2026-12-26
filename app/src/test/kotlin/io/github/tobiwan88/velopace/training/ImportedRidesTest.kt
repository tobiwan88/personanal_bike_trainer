package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.fit.FitActivity
import io.github.tobiwan88.velopace.home.FileImporter
import io.github.tobiwan88.velopace.storage.session.summarizeFinishedRides
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.workout.plan.Proposal
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Rides made elsewhere come in as .fit files, picked by hand or fetched from Garmin, which share this path. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportedRidesTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication
    private val importer = FileImporter(app, app.database)
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)
    private val today = dayOf(System.currentTimeMillis()).minusDays(1)

    @AfterTest
    fun close() = app.database.close()

    private suspend fun importRideOn(daysAgo: Long) {
        val start = today.minusDays(daysAgo).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val samples = List(3600) { RideSample(start + it * 1000L, powerWatts = 130) }
        importer.importRide(FitActivity.encode(samples, 200, false), "Outdoors", settings)
        app.database.sessions().summarizeFinishedRides()
    }

    private suspend fun state() = withTimeout(10_000) {
        app.database.observeTraining(flowOf(today), flowOf(null)).first()
    }

    @Test
    fun `an imported ride ends the break and counts in the week`() = runBlocking {
        app.database.riderSettings().saveSettings(settings, today.minusDays(60))
        importRideOn(daysAgo = 30)
        assertIs<Proposal.EaseBackIn>(state().today.proposal)

        importRideOn(daysAgo = 0)

        val after = state()
        assertNull(after.today.proposal)
        assertEquals(1, after.today.advice.week.count { it.isDone })
    }
}
