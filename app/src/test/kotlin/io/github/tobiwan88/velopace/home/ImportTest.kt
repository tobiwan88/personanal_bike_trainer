package io.github.tobiwan88.velopace.home

import android.net.Uri
import android.os.Looper
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.SourceRide
import io.github.tobiwan88.velopace.fit.FitActivity
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication
    private val importer = FileImporter(app, app.database)
    private val settings = RiderSettings(ftpWatts = 250, weightKg = 75.0)

    private fun ride(startMs: Long = 1_700_000_000_000) =
        FitActivity.encode(List(60) { RideSample(startMs + it * 1000, powerWatts = 200) }, 250, false)

    private fun file(name: String, bytes: ByteArray): Uri =
        Uri.fromFile(File(app.cacheDir, name).apply { writeBytes(bytes) })

    private fun gzipped(bytes: ByteArray) = ByteArrayOutputStream()
        .also { output -> GZIPOutputStream(output).use { it.write(bytes) } }
        .toByteArray()

    private fun import(document: Uri) = runBlocking { importer.import(document, settings) }

    @Test
    fun `source and file imports share the same ride`() = runBlocking {
        val bytes = ride()
        val first = importer.importRide(SourceRide("42", 1_700_000_000_000, bytes), "Garmin", settings)
        val again = assertIs<Imported.Ride>(importer.import(file("copy.fit", bytes), settings))
        assertTrue(first.isNew)
        assertEquals(Imported.Ride(first.sessionId, false), again)
    }

    @Test
    fun `a compressed ride is unpacked and named without both endings`() {
        val imported = assertIs<Imported.Ride>(import(file("morning.FIT.gz", gzipped(ride()))))

        assertEquals("morning", runBlocking { app.database.sessions().find(imported.sessionId) }?.title)
    }

    @Test
    fun `the size limit counts what a compressed ride unpacks to`() {
        val bomb = file("bomb.fit.gz", gzipped(ByteArray(21 * 1024 * 1024)))

        assertEquals("The .fit file is too large", assertFailsWith<IllegalArgumentException> { import(bomb) }.message)
    }

    @Test
    fun `a broken compressed file is reported`() {
        assertFailsWith<IOException> { import(file("broken.fit.gz", ride())) }
    }

    @Test
    fun `a ride from the future is rejected`() {
        val later = System.currentTimeMillis() + 2.days.inWholeMilliseconds

        assertEquals(
            "The ride lies in the future",
            assertFailsWith<IllegalArgumentException> { import(file("later.fit", ride(later))) }.message,
        )
    }

    @Test
    fun `a file nobody can name does not stop a batch, which leaves the editor alone`() {
        runBlocking { app.database.riderSettings().saveSettings(settings) }
        val viewModel = HomeViewModel(app)
        val editor = HomeDestination.Editor(null, "Draft", emptyList(), HomeDestination.Workouts, isChanged = true)
        viewModel.navigateTo(editor)
        val messages = mutableListOf<String>()
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch { viewModel.messages.collect(messages::add) }

        viewModel.importFiles(listOf(Uri.fromFile(File(app.cacheDir, "missing.fit")), file("good.fit", ride())))
        val deadline = System.currentTimeMillis() + 10_000
        while (messages.isEmpty() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        scope.cancel()

        assertTrue(messages.isNotEmpty())
        assertEquals("1 imported, 1 failed, first missing.fit", messages.single())
        assertEquals(editor, viewModel.destination.value)
    }
}
