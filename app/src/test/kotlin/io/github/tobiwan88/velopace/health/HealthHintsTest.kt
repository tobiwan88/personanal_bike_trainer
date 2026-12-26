package io.github.tobiwan88.velopace.health

import android.content.Context
import androidx.health.connect.client.records.Record
import io.github.tobiwan88.velopace.ui.home.HealthAvailability
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthHintsTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private var now = noonOf(monday)

    /** How far each reading of Health Connect reached. */
    private val readUpTo = mutableSetOf<Instant>()

    private val records = object : HealthRecords {
        override suspend fun grantedPermissions() = HealthConnect.PERMISSIONS

        override suspend fun <T : Record> read(type: KClass<T>, from: Instant, to: Instant): List<T> {
            readUpTo += to
            return emptyList()
        }
    }

    private fun noonOf(day: LocalDate) = day.atTime(12, 0).toInstant(ZoneOffset.UTC)

    @Test
    fun `what Health Connect says is read again on a new day, while that is watched`() = runTest {
        val preferences = RuntimeEnvironment.getApplication().getSharedPreferences("hints", Context.MODE_PRIVATE)
        val healthConnect = HealthConnect(
            preferences,
            availability = { HealthAvailability.AVAILABLE },
            records = { records },
            now = { now },
            zone = { ZoneOffset.UTC },
        )
        healthConnect.isOn = true
        val hints = HealthHints(healthConnect, this)
        val days = MutableStateFlow(monday)

        val watching = launch { hints.keepCurrent(days) }
        advanceUntilIdle()
        assertEquals(setOf(noonOf(monday)), readUpTo)

        now = noonOf(monday.plusDays(1))
        days.value = monday.plusDays(1)
        advanceUntilIdle()
        assertEquals(setOf(noonOf(monday), noonOf(monday.plusDays(1))), readUpTo)

        watching.cancel()
        now = noonOf(monday.plusDays(2))
        days.value = monday.plusDays(2)
        advanceUntilIdle()
        assertEquals(2, readUpTo.size)
    }
}
