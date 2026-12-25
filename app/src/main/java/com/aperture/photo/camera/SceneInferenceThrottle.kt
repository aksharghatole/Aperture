package com.aperture.photo.camera

/**
 * Admission policy for optional semantic scene inference.
 *
 * Keeps expensive model execution off the frame-by-frame path: at most one inference
 * may be active and a new one is admitted every 500 ms at most. This leaves room for the
 * three-sample evidence tracker to build consensus inside its 700 ms maximum sample gap.
 * Call reset when the camera surface is hidden or the model is closed.
 */
internal class SceneInferenceThrottle(
    private val minimumIntervalMillis: Long = 500L
) {
    init { require(minimumIntervalMillis > 0L) }

    private var lastStartedAtMillis: Long? = null

    @Synchronized
    fun shouldStart(nowMillis: Long, enabled: Boolean, inferenceInFlight: Boolean): Boolean {
        if (!enabled) {
            lastStartedAtMillis = null
            return false
        }
        if (nowMillis < 0L || inferenceInFlight) return false
        val previous = lastStartedAtMillis
        if (previous != null) {
            // A non-monotonic clock must never bypass the cadence limit.
            if (nowMillis < previous || nowMillis - previous < minimumIntervalMillis) return false
        }
        lastStartedAtMillis = nowMillis
        return true
    }

    @Synchronized
    fun reset() {
        lastStartedAtMillis = null
    }
}
