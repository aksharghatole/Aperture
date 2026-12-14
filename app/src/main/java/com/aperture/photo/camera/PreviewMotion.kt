package com.aperture.photo.camera

import kotlin.math.abs

/** Frame change proxy; cannot distinguish camera motion from subject motion. */
data class PreviewMotion(val meanResidual: Float, val changedFraction: Float) {
    val substantialChange: Boolean get() = meanResidual >= 12f && changedFraction >= .20f
}

internal class PreviewMotionTracker {
    private var previous: IntArray? = null
    fun clear() { previous = null }

    fun update(samples: IntArray): PreviewMotion? {
        if (samples.isEmpty() || samples.any { it !in 0..255 }) {
            clear()
            return null
        }
        val old = previous
        if (old == null || old.size != samples.size) {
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
        return PreviewMotion(residual / samples.size, changed.toFloat() / samples.size)
    }
}
