package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class WorkoutPlaybackTest {
    private val playback = WorkoutPlayback(
        Workout(
            "test",
            listOf(
                WorkoutStep(10.minutes, StepTarget.FtpPercent(50.0, 100.0)),
                WorkoutStep(5.minutes, StepTarget.FreeRide),
            ),
        ),
    )

    @Test
    fun `target interpolates within a step and scales with intensity`() {
        val halfway = playback.advance(5.minutes, linkReady = true)

        assertEquals(TrainerLoad.TargetPower(150), halfway.targetLoad(ftpWatts = 200))
        assertEquals(TrainerLoad.TargetPower(158), halfway.adjustIntensity(5).targetLoad(ftpWatts = 200))
    }

    @Test
    fun `clock keeps running through a short link outage`() {
        val recovered = playback.advance(20.seconds, linkReady = false).advance(1.seconds, linkReady = true)

        assertEquals(21.seconds, recovered.position)
        assertFalse(recovered.isPaused)
    }

    @Test
    fun `long link outage pauses until the rider resumes after reconnect`() {
        val outage = playback.advance(20.seconds, linkReady = false).advance(1.seconds, linkReady = false)
        val resumedWithoutLink = outage.resume().advance(1.seconds, linkReady = false)
        val reconnected = resumedWithoutLink.advance(1.seconds, linkReady = true)

        assertTrue(outage.isPaused)
        assertTrue(resumedWithoutLink.isPaused)
        assertTrue(reconnected.isPaused)
        assertEquals(21.seconds, reconnected.resume().advance(1.seconds, linkReady = true).position)
    }

    @Test
    fun `paused workout releases resistance and stops the clock`() {
        val paused = playback.pause().advance(1.minutes, linkReady = true)

        assertEquals(0.seconds, paused.position)
        assertEquals(TrainerLoad.Free, paused.targetLoad(ftpWatts = 200))
    }

    @Test
    fun `skipping the last step finishes the workout`() {
        val lastStep = playback.skipStep()

        assertEquals(1, lastStep.stepIndex)
        assertTrue(lastStep.skipStep().isFinished)
    }
}
