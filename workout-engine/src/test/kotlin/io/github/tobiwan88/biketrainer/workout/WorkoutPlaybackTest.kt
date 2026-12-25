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

    private val riding = playback.advance(1.seconds, linkReady = true, isPedaling = true)

    @Test
    fun `target interpolates within a step and scales with intensity`() {
        val halfway = playback.advance(5.minutes, linkReady = true, isPedaling = true)

        assertEquals(TrainerLoad.TargetPower(150), halfway.targetLoad(ftpWatts = 200))
        assertEquals(TrainerLoad.TargetPower(158), halfway.adjustIntensity(5).targetLoad(ftpWatts = 200))
    }

    @Test
    fun `clock keeps running through a short link outage`() {
        val recovered = riding.advance(20.seconds, linkReady = false, isPedaling = true).advance(1.seconds, linkReady = true, isPedaling = true)

        assertEquals(22.seconds, recovered.position)
        assertFalse(recovered.isPaused)
    }

    @Test
    fun `long link outage pauses until the rider resumes after reconnect`() {
        val outage = riding.advance(20.seconds, linkReady = false, isPedaling = true).advance(1.seconds, linkReady = false, isPedaling = true)
        val resumedWithoutLink = outage.resume().advance(1.seconds, linkReady = false, isPedaling = true)
        val reconnected = resumedWithoutLink.advance(1.seconds, linkReady = true, isPedaling = true)

        assertTrue(outage.isPaused)
        assertTrue(resumedWithoutLink.isPaused)
        assertTrue(reconnected.isPaused)
        assertEquals(22.seconds, reconnected.resume().advance(1.seconds, linkReady = true, isPedaling = true).position)
    }

    @Test
    fun `paused workout releases resistance and stops the clock`() {
        val paused = playback.pause().advance(1.minutes, linkReady = true, isPedaling = true)

        assertEquals(0.seconds, paused.position)
        assertEquals(TrainerLoad.Free, paused.targetLoad(ftpWatts = 200))
    }

    @Test
    fun `clock waits for the first pedal stroke`() {
        val waiting = playback.advance(1.minutes, linkReady = true, isPedaling = false)

        assertEquals(0.seconds, waiting.position)
        assertEquals(TrainerLoad.Free, waiting.targetLoad(ftpWatts = 200))
        assertEquals(1.seconds, waiting.advance(1.seconds, linkReady = true, isPedaling = true).position)
    }

    @Test
    fun `standing still pauses until the pedals turn again`() {
        val riding = playback.advance(10.seconds, linkReady = true, isPedaling = true)
        val stopped = riding
            .advance(2.seconds, linkReady = true, isPedaling = false)
            .advance(1.minutes, linkReady = true, isPedaling = false)

        assertEquals(12.seconds, stopped.position)
        assertTrue(stopped.clock.isHalted)
        assertEquals(13.seconds, stopped.advance(1.seconds, linkReady = true, isPedaling = true).position)
    }

    @Test
    fun `skipping the last step finishes the workout`() {
        val lastStep = playback.skipStep()

        assertEquals(1, lastStep.stepIndex)
        assertTrue(lastStep.skipStep().isFinished)
    }
}
