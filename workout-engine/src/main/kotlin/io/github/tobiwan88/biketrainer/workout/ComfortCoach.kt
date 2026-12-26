package io.github.tobiwan88.biketrainer.workout

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class ComfortNotice { DRINK, FAN, HIGH_HEART_RATE }

/**
 * Decides once a second which reminder or notice the rider sees.
 * It only talks: the trainer's load is never touched.
 */
class ComfortCoach(
    private val drinkEvery: Duration?,
    remindOfFan: Boolean,
    maxHeartRateBpm: Int?,
) {
    private val highAboveBpm = maxHeartRateBpm?.let { it * HIGH_SHARE_OF_MAXIMUM }
    private val recentlyHigh = ArrayDeque<Boolean>()
    private var notice: ComfortNotice? = null
    private var noticeSeconds = 0
    private var isFanDue = remindOfFan
    private var drinksReminded = 0
    private var heartRateQuietSeconds = 0

    /** Call for each second ridden. Without [isQuietMoment] the reminders wait, a high heart rate does not. */
    fun nextSecond(ridden: Duration, heartRateBpm: Int?, isQuietMoment: Boolean): ComfortNotice? {
        if (noticeSeconds > 0 && --noticeSeconds == 0) notice = null
        if (heartRateQuietSeconds > 0) heartRateQuietSeconds--
        val drinksDue = drinkEvery?.let { (ridden / it).toInt() } ?: 0
        when {
            isHeartRateStayingHigh(heartRateBpm) && heartRateQuietSeconds == 0 -> {
                heartRateQuietSeconds = HEART_RATE_REPEAT_SECONDS
                show(ComfortNotice.HIGH_HEART_RATE, HEART_RATE_NOTICE_SECONDS)
            }
            notice != null || !isQuietMoment -> Unit
            isFanDue && ridden >= FAN_AFTER -> {
                isFanDue = false
                show(ComfortNotice.FAN, REMINDER_SECONDS)
            }
            drinksDue > drinksReminded -> {
                drinksReminded = drinksDue
                show(ComfortNotice.DRINK, REMINDER_SECONDS)
            }
        }
        return notice
    }

    /** Riding stopped, so what the heart did before no longer counts as sustained. */
    fun interrupt() = recentlyHigh.clear()

    private fun show(next: ComfortNotice, seconds: Int) {
        notice = next
        noticeSeconds = seconds
    }

    /** Most of the last two minutes, so that neither a spike nor one low reading decides. */
    private fun isHeartRateStayingHigh(bpm: Int?): Boolean {
        val threshold = highAboveBpm ?: return false
        recentlyHigh.addLast(bpm != null && bpm > threshold)
        if (recentlyHigh.size > HEART_RATE_WINDOW_SECONDS) recentlyHigh.removeFirst()
        return recentlyHigh.count { it } >= HIGH_SECONDS_IN_WINDOW
    }

    private companion object {
        const val HIGH_SHARE_OF_MAXIMUM = 0.95
        const val HEART_RATE_WINDOW_SECONDS = 120
        const val HIGH_SECONDS_IN_WINDOW = 108
        const val HEART_RATE_REPEAT_SECONDS = 600
        const val HEART_RATE_NOTICE_SECONDS = 15
        const val REMINDER_SECONDS = 10
        val FAN_AFTER = 5.minutes
    }
}

/** Away from the start of a step and from its countdown, where the target has to be seen. */
val WorkoutPlayback.isQuietMoment: Boolean
    get() = step.duration - stepRemaining >= 10.seconds && stepRemaining >= 20.seconds
