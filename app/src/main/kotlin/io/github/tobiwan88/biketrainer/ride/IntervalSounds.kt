package io.github.tobiwan88.biketrainer.ride

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import io.github.tobiwan88.biketrainer.workout.IntervalCue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Beeps on top of the rider's music, which is only turned down while they sound. */
class IntervalSounds(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    /** Returns once [cues] ends and the last beep has sounded. */
    suspend fun play(cues: Flow<IntervalCue>) {
        // Without a free audio channel the ride goes on in silence.
        val tones = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
        } catch (_: RuntimeException) {
            return
        }
        try {
            cues.collectLatest { cue ->
                audio.requestAudioFocus(focus)
                when (cue) {
                    IntervalCue.COUNTDOWN -> tones.startTone(ToneGenerator.TONE_PROP_BEEP, COUNTDOWN_BEEP_MILLIS)
                    IntervalCue.CHANGE -> tones.startTone(ToneGenerator.TONE_CDMA_HIGH_L, CHANGE_BEEP_MILLIS)
                    IntervalCue.NOTICE -> tones.startTone(ToneGenerator.TONE_PROP_BEEP2, CHANGE_BEEP_MILLIS)
                }
                delay(FOCUS_HOLD)
                audio.abandonAudioFocusRequest(focus)
            }
        } finally {
            audio.abandonAudioFocusRequest(focus)
            tones.release()
        }
    }

    private companion object {
        const val COUNTDOWN_BEEP_MILLIS = 150
        const val CHANGE_BEEP_MILLIS = 600

        /** Longer than the second between two beeps, so that the music does not swell in between. */
        val FOCUS_HOLD = 1.3.seconds
    }
}
