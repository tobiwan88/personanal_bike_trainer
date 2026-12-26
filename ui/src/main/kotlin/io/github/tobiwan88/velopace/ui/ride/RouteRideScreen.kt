package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.route.RouteRideState
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.ElevationProfile
import io.github.tobiwan88.velopace.ui.chart.MapAttribution
import io.github.tobiwan88.velopace.ui.chart.MapBackdrop
import io.github.tobiwan88.velopace.ui.chart.RouteMap
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.theme.TrainingZone
import io.github.tobiwan88.velopace.workout.ComfortNotice

@Composable
fun RouteRideScreen(
    ride: RouteRideState,
    link: TrainerLink,
    telemetry: TrainerTelemetry,
    actions: RideActions,
    adjustDifficulty: (direction: Int) -> Unit,
    map: MapBackdrop? = null,
    comfort: ComfortNotice? = null,
    capabilities: TrainerCapabilities = TrainerCapabilities(),
) {
    // Kept here, above the layouts that differ between portrait and landscape.
    var isTilted by rememberSaveable { mutableStateOf(false) }
    val tilt = Tilt(map?.isTopo == true && isTilted) { isTilted = !isTilted }
    val instruction = rideNotice(ride, link) ?: comfortNotice(comfort) ?: Instruction.Ride(
        TrainingZone.ofGradePercent(ride.gradePercent).color,
        left = Figure((ride.remainingMeters / 1000).toDecimals(1), stringResource(R.string.km_to_go)),
        right = Figure(ride.gradePercent.toDecimals(1), stringResource(R.string.percent_grade)),
    )
    RideLayout(
        instruction = instruction,
        mainFigure = powerFigure(telemetry),
        figures = listOf(
            Figure(ride.speedKph.toDecimals(1), stringResource(R.string.speed)),
            cadenceFigure(telemetry),
            heartRateFigure(telemetry),
        ),
        planWeight = 2f,
        plan = { area, covered -> RouteView(ride, map, tilt, area, covered) },
        note = trainerNote(capabilities),
        pause = actions.pause.takeUnless { ride.clock.isPaused },
    ) { arrangement ->
        if (capabilities.roadGrade) {
            AdjustRow(
                stringResource(R.string.less_difficulty),
                stringResource(R.string.more_difficulty),
                stringResource(R.string.percent, ride.difficultyPercent),
                stringResource(R.string.difficulty_set),
                adjustDifficulty,
            )
        }
        // A low screen needs that line's height for the profile.
        HaltableControls(ride.clock, actions, saysSaved = !arrangement.isLowLandscape) {
            PauseAndLock(actions.pause, arrangement.lock)
        }
    }
}

private class Tilt(val isOn: Boolean, val toggle: () -> Unit)

/** Where the space is wide and low, the map takes its full height beside the line and the profile. */
@Composable
private fun RouteView(
    ride: RouteRideState,
    map: MapBackdrop?,
    tilt: Tilt,
    modifier: Modifier,
    covered: Modifier,
) = BoxWithConstraints(modifier) {
    val climb = ride.route.ascentMetersAfter(ride.distanceMeters).toDecimals(0)
    val time = ride.clock.ridden.toClock()
    val gap = Arrangement.spacedBy(6.dp)
    val routeMap: @Composable (Modifier) -> Unit = {
        val toggle = tilt.toggle.takeIf { map?.isTopo == true }
        RouteMap(ride.route, map, ride.distanceMeters, it, tilt.isOn, toggle, covered)
    }
    val profile: @Composable (Modifier) -> Unit = { ElevationProfile(ride.route, it, ride.distanceMeters) }
    if (maxHeight < 96.dp) {
        Column(verticalArrangement = gap) {
            PlanLine(stringResource(R.string.ascent_left, climb), time)
            profile(Modifier.weight(1f).fillMaxWidth())
        }
    } else if (maxWidth > maxHeight * WIDE_AREA_RATIO) {
        Column(verticalArrangement = gap) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                routeMap(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(2f), gap) {
                    PlanLine(stringResource(R.string.ascent_left, climb), time)
                    profile(Modifier.weight(1f).fillMaxWidth())
                }
            }
            if (map != null) MapAttribution(map.isTopo, covered)
        }
    } else {
        Column(verticalArrangement = gap) {
            PlanLine(ride.route.name, stringResource(R.string.climb_left, climb, time))
            routeMap(Modifier.weight(2f).fillMaxWidth())
            if (map != null) MapAttribution(map.isTopo, covered)
            profile(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

private const val WIDE_AREA_RATIO = 2.5f
