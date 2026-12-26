package io.github.tobiwan88.velopace.training

import android.content.Intent
import android.os.Looper
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CurrentDayTest {
    private val app = RuntimeEnvironment.getApplication()
    private val monday = LocalDate.of(2027, 1, 4)
    private var now = monday
    private val days = app.observeCurrentDay { now }

    @Test
    fun `midnight is noticed while the app is in front`() = runBlocking {
        val received = days.produceIn(this)
        assertEquals(monday, received.receive())

        now = monday.plusDays(1)
        app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(monday.plusDays(1), received.receive())
        received.cancel()
    }

    @Test
    fun `a return from the background reads the day again`() = runBlocking {
        assertEquals(monday, days.first())

        now = monday.plusDays(2)

        assertEquals(monday.plusDays(2), days.first())
    }
}
