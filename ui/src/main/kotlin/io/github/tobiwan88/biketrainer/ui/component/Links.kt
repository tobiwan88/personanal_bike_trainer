package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration

/** [text] in which every label of [links] that it contains opens its address. */
internal fun linked(text: String, vararg links: Pair<String, String>): AnnotatedString = buildAnnotatedString {
    append(text)
    val underlined = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    for ((label, address) in links) {
        val start = text.indexOf(label)
        if (start >= 0) addLink(LinkAnnotation.Url(address, underlined), start, start + label.length)
    }
}

internal val MapSources = arrayOf(
    "OpenFreeMap" to "https://openfreemap.org",
    "OpenMapTiles" to "https://openmaptiles.org",
    "OpenStreetMap" to "https://www.openstreetmap.org/copyright",
    "Mapterhorn" to "https://mapterhorn.com/attribution",
)
