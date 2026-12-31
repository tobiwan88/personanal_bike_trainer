package io.github.tobiwan88.velopace.ui.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.domain.AerobicDecoupling
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.aerobicDecoupling
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.home.Quiet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Decoupling(samples: List<RideSample>, ftpWatts: Int) {
    val result by produceState<AerobicDecoupling?>(null, samples, ftpWatts) {
        value = withContext(Dispatchers.Default) { aerobicDecoupling(samples, ftpWatts) }
    }
    result?.let {
        Text(stringResource(R.string.decoupling_title, it.percent.toDecimals(1)), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.decoupling_ratio, it.minutes, it.firstRatio.toDecimals(2), it.secondRatio.toDecimals(2)))
        Quiet(stringResource(R.string.decoupling_hint))
    }
}
