package io.github.tobiwan88.velopace.home

import android.content.ContentResolver
import android.net.Uri
import io.github.tobiwan88.velopace.domain.InputException
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.fit.FitActivity
import io.github.tobiwan88.velopace.storage.session.SessionDao
import io.github.tobiwan88.velopace.storage.session.recordedSamples
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes a recorded ride as a .fit file into the [document] the rider picked. */
suspend fun exportFit(sessions: SessionDao, files: ContentResolver, sessionId: Long, document: Uri) {
    val session = sessions.find(sessionId) ?: return
    val samples = sessions.recordedSamples(sessionId)
    withContext(Dispatchers.IO) {
        val isVirtualRoute = samples.any { it.distanceMeters != null }
        val file = FitActivity.encode(samples, session.ftpWatts, isVirtualRoute)
        val output = files.openOutputStream(document, "wt")
            ?: throw InputException(Problem.FILE_UNWRITABLE, "File cannot be written")
        output.use { it.write(file) }
    }
}
