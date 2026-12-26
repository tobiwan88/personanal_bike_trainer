package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.FetchReport
import io.github.tobiwan88.velopace.domain.InvalidResponse
import io.github.tobiwan88.velopace.domain.RateLimited
import io.github.tobiwan88.velopace.domain.RestingHeartRate
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideSource
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.SourceRide
import io.github.tobiwan88.velopace.fit.FitActivity
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceImportTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication
    private val source = FakeSource()
    private val imports: SourceImport

    init {
        // A stored key makes the source active. The fake never reads it, as there is no Android key store here.
        File(app.noBackupFilesDir, "Fake").writeText("")
        imports = SourceImport(
            app, FileImporter(app, app.database), CoroutineScope(Dispatchers.Unconfined), "Fake", 0, 0, 0, { "" }, { source },
        )
    }

    @Test
    fun `the hints of any number of sources arrive, also of none`() = runBlocking {
        suspend fun hintsOf(count: Int) = withTimeout(10.seconds) { latestHints(List(count) { imports }).first() }

        assertEquals(emptyList(), hintsOf(0))
        assertEquals(listOf(null), hintsOf(1))
        assertEquals(listOf(null, null), hintsOf(2))
    }

    private fun fetch(): String {
        imports.fetch(RiderSettings(ftpWatts = 250, weightKg = 75.0))
        return runBlocking { withTimeout(10.seconds) { imports.state.first { !it.busy }.message } }
    }

    @Test
    fun `a ride that is already here is not downloaded again`() {
        assertEquals("Added 1 · Already here 0 · Unreadable 0 · Download failed 0", fetch())
        assertEquals("Added 0 · Already here 1 · Unreadable 0 · Download failed 0", fetch())
        assertEquals(1, source.downloads)
    }

    @Test
    fun `missing rides and the limit are told apart`() {
        source.report = FetchReport(unreadable = 2, failed = 3, capped = true)

        assertEquals(
            "Older rides were not checked: one import stops at a limit. Import them from .fit files.\n" +
                "Added 1 · Already here 0 · Unreadable 2 · Download failed 3",
            fetch(),
        )
    }

    @Test
    fun `a failed recovery value leaves the import and the other value alone`() {
        source.sleep = { throw InvalidResponse() }

        assertEquals(
            "Sleep or resting heart rate could not be read.\nAdded 1 · Already here 0 · Unreadable 0 · Download failed 0",
            fetch(),
        )
        assertEquals(RestingHeartRate(70, 60), imports.hints.value?.second?.restingHeartRate)

        source.sleep = { 5.hours }
        source.heart = { throw RateLimited(System.currentTimeMillis() + 60_000) }
        fetch()

        assertEquals(5.hours, imports.hints.value?.second?.lastNightSleep)
        assertEquals(RestingHeartRate(70, 60), imports.hints.value?.second?.restingHeartRate)
    }

    private class FakeSource : RideSource {
        var downloads = 0
        var report = FetchReport()
        var sleep: () -> Duration? = { null }
        var heart: () -> RestingHeartRate? = { RestingHeartRate(70, 60) }

        override suspend fun fetch(
            wants: suspend (SourceRide) -> Boolean,
            accept: suspend (SourceRide, ByteArray) -> Unit,
        ): FetchReport {
            val start = 1_700_000_000_000
            val ride = SourceRide("42", start)
            if (wants(ride)) {
                downloads++
                accept(ride, FitActivity.encode(List(60) { RideSample(start + it * 1000, powerWatts = 200) }, 250, false))
            }
            return report
        }

        override fun lastNightSleep(today: LocalDate) = sleep()

        override fun restingHeartRate(today: LocalDate) = heart()
    }
}
