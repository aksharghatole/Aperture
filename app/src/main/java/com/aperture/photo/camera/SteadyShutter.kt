package com.aperture.photo.camera

internal enum class SteadyShutterStep { WAITING, COUNTDOWN, CAPTURE, LOST_EVIDENCE, TIMED_OUT, FINISHED }

/** One countdown and at most one capture for each explicit arm. */
internal class SteadyShutter(private val armedAt: Long) {
    var countdownStartedAt: Long? = null
        private set
    private var finished = false
    private var lastReadyAt: Long? = null

    fun update(now: Long, ready: Boolean): SteadyShutterStep {
        if (finished) return SteadyShutterStep.FINISHED
        if (now < armedAt || now - armedAt >= SteadinessTracker.ShotTimeoutMillis) {
            finished = true
            return SteadyShutterStep.TIMED_OUT
        }
        val start = countdownStartedAt
        if (!ready) {
            if (start == null) return SteadyShutterStep.WAITING
            finished = true
            return SteadyShutterStep.LOST_EVIDENCE
        }
        val previousReady = lastReadyAt
        if (start != null && previousReady != null && (now < previousReady || now - previousReady > MaxEvidenceGapMillis)) {
            finished = true
            return SteadyShutterStep.LOST_EVIDENCE
        }
        lastReadyAt = now
        if (start == null) {
            countdownStartedAt = now
        } else if (now - start >= CountdownMillis) {
            finished = true
            return SteadyShutterStep.CAPTURE
        }
        return SteadyShutterStep.COUNTDOWN
    }

    private companion object {
        const val CountdownMillis = 1_000L
        const val MaxEvidenceGapMillis = 500L
    }
}
