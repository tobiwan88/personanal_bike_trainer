package io.github.tobiwan88.velopace.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import io.github.tobiwan88.velopace.training.TrainingState
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.detail.SessionActions
import io.github.tobiwan88.velopace.ui.detail.SessionScreen
import java.text.DateFormat
import java.util.Date

@Composable
fun SessionRoute(
    viewModel: HomeViewModel,
    session: HomeDestination.Session,
    training: TrainingState?,
    back: () -> Unit,
) {
    val fitPicker = rememberLauncherForActivityResult(CreateDocument(BINARY_FILE)) { document ->
        document?.let { viewModel.exportSession(session.id, it) }
    }
    // Formatted here, so that a change of language shows at once.
    val startedAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(session.startedAtMs))
    val resources = LocalResources.current
    SessionScreen(
        session.title,
        startedAt,
        session.samples,
        session.ftpWatts,
        session.effort,
        session.estimatedFtpWatts,
        session.isImported,
        SessionActions(
            rate = { viewModel.rate(session, it) },
            useFtp = viewModel::useFtp,
            exportFit = { fitPicker.launch("${resources.workoutTitle(session.title)}.fit") }.takeUnless { session.isImported },
            delete = { viewModel.deleteSession(session.id) },
            back = back,
        ),
        endsIntensityPercent = session.estimatedFtpWatts?.let { training?.intensityEndedByFtp(it) },
        uncompletedTest = session.uncompletedTest,
        intervals = session.intervals,
        previousWorkouts = session.previousWorkouts,
        comparison = session.comparison,
        compareWorkout = { viewModel.compareWorkout(session.id, it) },
        difficulty = session.difficulty,
        limiter = session.limiter,
        setDifficulty = { viewModel.setDifficulty(session.id, it) },
        setLimiter = { viewModel.setLimiter(session.id, it) },
        note = session.note,
        saveNote = { viewModel.saveNote(session.id, it) },
    )
}
