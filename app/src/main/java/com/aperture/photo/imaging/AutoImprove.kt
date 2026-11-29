package com.aperture.photo.imaging

import android.graphics.Bitmap
import kotlin.math.ln
import kotlin.math.roundToInt

internal data class AutoToneSuggestion(
    val exposure: Float,
    val shadows: Float,
    val highlights: Float
)

/** Bounded global tone suggestion from a uniform, sampled 8-bit luma grid. */
internal object AutoImprove {
    private const val TargetMedian = 120f
    private const val MaxExposure = .7f
    private const val MaxShadows = .28f
    private const val MaxHighlights = .30f

    fun suggest(samples: IntArray): AutoToneSuggestion {
        require(samples.isNotEmpty())
        val histogram = IntArray(256)
        var shadows = 0
        var highlights = 0
        samples.forEach { sample ->
            val value = sample.coerceIn(0, 255)
            histogram[value]++
            if (value < 48) shadows++
            if (value > 232) highlights++
        }

        var median = 0
        var accumulated = 0
        val middle = (samples.size + 1) / 2
        for (value in histogram.indices) {
            accumulated += histogram[value]
            if (accumulated >= middle) {
                median = value
                break
            }
        }

        var exposure = (ln(TargetMedian / median.coerceAtLeast(1)) / ln(2f))
            .coerceIn(-MaxExposure, MaxExposure)
        val highlightFraction = highlights.toFloat() / samples.size
        val shadowFraction = shadows.toFloat() / samples.size
        if (highlightFraction > .10f && exposure > 0f) exposure = 0f

        val shadowLift = ((shadowFraction - .12f) * 1.25f).coerceIn(0f, MaxShadows)
        val highlightRecovery = ((highlightFraction - .04f) * 1.4f).coerceIn(0f, MaxHighlights)
        return AutoToneSuggestion(exposure, shadowLift, -highlightRecovery)
    }

    /** Samples at most about 128 rows and columns from an already downsampled editor preview. */
    fun apply(bitmap: Bitmap, current: Recipe): Recipe {
        val step = maxOf(1, maxOf(bitmap.width, bitmap.height) / 128)
        val row = IntArray(bitmap.width)
        val samples = ArrayList<Int>((bitmap.width / step + 1) * (bitmap.height / step + 1))
        var y = 0
        while (y < bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            var x = 0
            while (x < bitmap.width) {
                val pixel = row[x]
                samples += luma((pixel ushr 16) and 255, (pixel ushr 8) and 255, pixel and 255)
                x += step
            }
            y += step
        }
        val suggestion = suggest(samples.toIntArray())
        return current.copy(
            exposure = suggestion.exposure,
            shadows = suggestion.shadows,
            highlights = suggestion.highlights
        )
    }
}
