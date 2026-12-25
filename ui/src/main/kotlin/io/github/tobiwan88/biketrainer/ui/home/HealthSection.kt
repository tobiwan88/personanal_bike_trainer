package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton

enum class HealthAvailability { AVAILABLE, NEEDS_UPDATE, UNSUPPORTED }

/** [allowed] is only known while it is on. */
data class HealthSetting(
    val availability: HealthAvailability = HealthAvailability.UNSUPPORTED,
    val isOn: Boolean = false,
    val allowed: Set<HealthAccess> = emptySet(),
)

/** [turnOn] and [allow] ask for access. All of these act at once, without saving the settings. */
class HealthActions(
    val turnOn: () -> Unit = {},
    val turnOff: () -> Unit = {},
    val allow: () -> Unit = {},
    val manage: () -> Unit = {},
)

@Composable
internal fun HealthSection(setting: HealthSetting, actions: HealthActions) {
    Text(stringResource(R.string.health_connect), style = MaterialTheme.typography.titleLarge)
    when (setting.availability) {
        HealthAvailability.UNSUPPORTED -> Quiet(stringResource(R.string.health_unsupported))
        HealthAvailability.NEEDS_UPDATE -> Quiet(stringResource(R.string.health_needs_update))
        HealthAvailability.AVAILABLE -> {
            CheckRow(R.string.health_use, setting.isOn) { if (it) actions.turnOn() else actions.turnOff() }
            Quiet(stringResource(R.string.health_detail))
            Quiet(stringResource(R.string.health_rules))
            if (setting.isOn) {
                val names = HealthAccess.entries.filter { it in setting.allowed }.map { stringResource(it.label) }
                Text(
                    if (names.isEmpty()) {
                        stringResource(R.string.health_nothing_allowed)
                    } else {
                        stringResource(R.string.health_allowed, names.joinToString(", "))
                    },
                )
                if (setting.allowed.size < HealthAccess.entries.size) {
                    OutlineButton(stringResource(R.string.health_allow), Modifier.fillMaxWidth(), actions.allow)
                }
            }
            TextButton(actions.manage, Modifier.offset(x = (-12).dp)) {
                Text(stringResource(R.string.health_manage))
            }
        }
    }
}

private val HealthAccess.label: Int
    get() = when (this) {
        HealthAccess.EXERCISE -> R.string.health_exercise
        HealthAccess.SLEEP -> R.string.health_sleep
        HealthAccess.RESTING_HEART_RATE -> R.string.health_resting_heart_rate
    }
