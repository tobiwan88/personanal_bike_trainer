package io.github.tobiwan88.velopace.home

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class RestoreAndRestartTest {
    private val done = mutableListOf<String>()

    @Test
    fun `a map cache that cannot be cleared leaves nothing staged`() = runTest {
        assertFailsWith<IOException> {
            restoreAndRestart({ throw IOException("cache") }, { done += "staged" }, { done += "restarted" })
        }

        assertEquals(emptyList(), done)
    }

    @Test
    fun `a staged backup restarts the app even if its screen is gone meanwhile`() = runTest {
        val staging = CompletableDeferred<Unit>()
        val restore = launch {
            restoreAndRestart(
                { },
                {
                    staging.await()
                    done += "staged"
                },
                { done += "restarted" },
            )
        }
        runCurrent()

        restore.cancel()
        staging.complete(Unit)
        restore.join()

        assertEquals(listOf("staged", "restarted"), done)
    }

    @Test
    fun `a rejected backup does not restart the app`() = runTest {
        assertFailsWith<IOException> {
            restoreAndRestart({ }, { throw IOException("rejected") }, { done += "restarted" })
        }

        assertEquals(emptyList(), done)
    }
}
