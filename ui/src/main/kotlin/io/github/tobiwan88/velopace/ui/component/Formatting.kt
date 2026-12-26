package io.github.tobiwan88.velopace.ui.component

import java.util.Locale
import kotlin.time.Duration

internal const val NO_VALUE = "–"

internal fun Duration.toClock(): String = toComponents { hours, minutes, seconds, _ ->
    val locale = Locale.getDefault()
    if (hours > 0) "%d:%02d:%02d".format(locale, hours, minutes, seconds) else "%d:%02d".format(locale, minutes, seconds)
}

internal fun Double.toDecimals(digits: Int): String = "%.${digits}f".format(Locale.getDefault(), this)
