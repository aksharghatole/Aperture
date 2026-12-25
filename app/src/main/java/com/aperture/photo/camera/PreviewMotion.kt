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

internal class PreviewMotionTracker(
    private val minSampleIntervalMillis: Long = 120L,
    private val maxSampleGapMillis: Long = 1_000L
) {
    init {
        require(minSampleIntervalMillis > 0L)
        require(maxSampleGapMillis >= minSampleIntervalMillis)
    }

    private var previous: IntArray? = null
    private var previousAtMillis: Long? = null
    private var streak = 0

    fun clear() {
        previous = null
        previousAtMillis = null
        streak = 0
    }

    /**
     * Only temporally distinct preview frames may advance the motion streak.
     * Too-fast frames are ignored; clock regressions and long gaps discard history.
     */
    fun update(samples: IntArray, sampledAtMillis: Long): PreviewMotion? {
        if (sampledAtMillis < 0L || samples.isEmpty() || samples.any { it !in 0..255 }) {
            clear()
            return null
        }
        val old = previous
        val previousAt = previousAtMillis
        if (old == null || previousAt == null || old.size != samples.size) {
            streak = 0
            previous = samples.copyOf()
            previousAtMillis = sampledAtMillis
            return null
        }
        val elapsed = sampledAtMillis - previousAt
        if (elapsed <= 0L) {
            clear()
            return null
        }
        if (elapsed < minSampleIntervalMillis) return null
        if (elapsed > maxSampleGapMillis) {
            clear()
            previous = samples.copyOf()
            previousAtMillis = sampledAtMillis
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
        previousAtMillis = sampledAtMillis
        val motion = PreviewMotion(residual / samples.size, changed.toFloat() / samples.size)
        streak = if (motion.substantialChange) (streak + 1).coerceAtMost(3) else 0
        return motion.copy(consecutiveChanges = streak)
    }
}
