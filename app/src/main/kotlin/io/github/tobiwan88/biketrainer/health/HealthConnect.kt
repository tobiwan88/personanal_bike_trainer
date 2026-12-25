package io.github.tobiwan88.biketrainer.health

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.ui.home.HealthAvailability
import io.github.tobiwan88.biketrainer.ui.home.HealthSetting
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

/** [data] is null unless the rider turned Health Connect on and allowed something. */
data class HealthState(val setting: HealthSetting, val data: HealthData? = null)

/**
 * The only door to Health Connect. It reads and never writes, and nothing read is stored. While turned
 * off, which it is until the rider turns it on, Health Connect is not contacted at all.
 */
class HealthConnect(
    private val preferences: SharedPreferences,
    private val availability: () -> HealthAvailability,
    private val records: () -> HealthRecords,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    /** Kept outside the database, so that a restored backup never turns it on. */
    var isOn: Boolean
        get() = preferences.getBoolean(KEY_ON, false)
        set(value) = preferences.edit { putBoolean(KEY_ON, value) }

    /** What is known without asking Health Connect. */
    fun current() = HealthState(HealthSetting(availability(), isOn))

    suspend fun allowed(): Set<HealthAccess> =
        if (availability() == HealthAvailability.AVAILABLE) reader().allowed() else emptySet()

    suspend fun read(): HealthState {
        val state = current()
        if (!state.setting.isOn || state.setting.availability != HealthAvailability.AVAILABLE) return state
        val reader = reader()
        val allowed = reader.allowed()
        val data = if (allowed.isEmpty()) null else reader.read(allowed, now())
        return HealthState(state.setting.copy(allowed = allowed), data)
    }

    private fun reader() = HealthReader(records(), zone())

    companion object {
        private const val KEY_ON = "on"

        val PERMISSIONS = HealthAccess.entries.map { it.permission }.toSet()

        fun of(context: Context) = HealthConnect(
            context.getSharedPreferences("health_connect", Context.MODE_PRIVATE),
            availability = {
                when (HealthConnectClient.getSdkStatus(context)) {
                    HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.NEEDS_UPDATE
                    else -> HealthAvailability.UNSUPPORTED
                }
            },
            records = { HealthConnectRecords(HealthConnectClient.getOrCreate(context)) },
        )

        /** Where the rider sees and takes back what is allowed. */
        fun manageIntent(context: Context): Intent = HealthConnectClient.getHealthConnectManageDataIntent(context)
    }
}

private class HealthConnectRecords(private val client: HealthConnectClient) : HealthRecords {
    override suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    override suspend fun <T : Record> read(type: KClass<T>, from: Instant, to: Instant): List<T> {
        val found = mutableListOf<T>()
        var pageToken: String? = null
        do {
            val request = ReadRecordsRequest(type, TimeRangeFilter.between(from, to), pageToken = pageToken)
            val response = client.readRecords(request)
            found += response.records
            pageToken = response.pageToken
        } while (!pageToken.isNullOrEmpty())
        return found
    }
}
