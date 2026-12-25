package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.ui.R
import kotlin.math.roundToInt

@Composable
internal fun StepTarget.describe(ftpWatts: Int): String = when (this) {
    StepTarget.FreeRide -> stringResource(R.string.free)
    is StepTarget.FtpPercent -> {
        val from = (ftpWatts * start / 100).roundToInt()
        val to = (ftpWatts * end / 100).roundToInt()
        if (from == to) stringResource(R.string.watts, from) else stringResource(R.string.watts_range, from, to)
    }
}
