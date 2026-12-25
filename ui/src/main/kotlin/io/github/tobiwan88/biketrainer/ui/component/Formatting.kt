package io.github.tobiwan88.biketrainer.ui.component

import java.util.Locale
import kotlin.time.Duration

internal const val NO_VALUE = "–"

internal fun Duration.toClock(): String = toComponents { hours, minutes, seconds, _ ->
    if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

internal fun Double.toDecimals(digits: Int): String = "%.${digits}f".format(Locale.getDefault(), this)
