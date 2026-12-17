package com.aperture.photo.camera

import kotlin.math.abs

/** Frame change proxy; cannot distinguish camera motion from subject motion. */
data class PreviewMotion(val meanResidual: Float, val changedFraction: Float, val consecutiveChanges: Int = 0) {
    val substantialChange: Boolean get() = meanResidual >= 12f && changedFraction >= .20f

    /** Conservative shutter gate, not evidence that an individual subject is still.
     * Both measured signals must be quiet; unknown or invalid readings must not authorize capture.
     */
    internal val quietEnoughForCapture: Boolean
        get() = meanResidual >= 0f && meanResidual < 12f &&
            changedFraction >= 0f && changedFraction < .20f && consecutiveChanges == 0
}

internal class PreviewMotionTracker {
    private var previous: IntArray? = null
    private var streak = 0
    fun clear() { previous = null; streak = 0 }

    fun update(samples: IntArray): PreviewMotion? {
        if (samples.isEmpty() || samples.any { it !in 0..255 }) {
            clear()
            return null
        }
        val old = previous
        if (old == null || old.size != samples.size) {
            streak = 0
            previous = samples.copyOf()
            return null
        }
        var sum = 0L
        for (i in samples.indices) sum += samples[i] - old[i]
        val offset = sum.toFloat() / samples.size
        var residual = 0f
        var changed = 0
        for (i in samples.indices) {
            val delta = abs(samples[i] - old[i] - offset)
            residual += delta
            if (delta >= 20f) changed++
        }
        samples.copyInto(old)
        val motion = PreviewMotion(residual / samples.size, changed.toFloat() / samples.size)
        streak = if (motion.substantialChange) (streak + 1).coerceAtMost(3) else 0
        return motion.copy(consecutiveChanges = streak)
    }
}
