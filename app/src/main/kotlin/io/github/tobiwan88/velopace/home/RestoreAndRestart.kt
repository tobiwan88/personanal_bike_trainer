package io.github.tobiwan88.velopace.home

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** A staged backup replaces the data at any later start, so once it is staged nothing may stop the [restart]. */
internal suspend fun restoreAndRestart(
    forgetTiles: suspend () -> Unit,
    stage: suspend () -> Unit,
    restart: () -> Unit,
) {
    forgetTiles()
    withContext(NonCancellable) {
        stage()
        restart()
    }
}
