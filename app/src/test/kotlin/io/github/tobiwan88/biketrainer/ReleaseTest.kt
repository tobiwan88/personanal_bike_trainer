package io.github.tobiwan88.biketrainer

import io.github.tobiwan88.biketrainer.ui.home.Releases
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReleaseTest {
    @Test
    fun `the app being built is the newest release in its notes`() {
        val app = RuntimeEnvironment.getApplication()
        val built = app.packageManager.getPackageInfo(app.packageName, 0)
        val newest = Releases.first()

        assertEquals(built.versionName, newest.version)
        // Each APK's code is ten times the version code plus its CPU's digit; the changelog takes the highest, 3.
        assertEquals("release_${built.longVersionCode / 10}3", app.resources.getResourceEntryName(newest.notes))
    }
}
