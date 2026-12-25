package com.aperture.photo.imaging

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PhotoReview(
    val sampleCount: Int, val meanLuma: Int, val nearBlackPercent: Int,
    val nearWhitePercent: Int, val channelClippingPercent: Int,
    val tonalSpan: Int, val detailPercent: Int?, val findings: List<String>,
    /** Conservative warmth adjustment inferred from distributed low-chroma source pixels. */
    val neutralWarmthCorrection: Float? = null,
    /** Conservative green/magenta adjustment inferred from the same distributed samples. */
    val neutralTintCorrection: Float? = null,
    val colorHighlightPercent: Int = 0,
    /** Share of sampled rendered pixels in a dark tonal band; does not measure recoverable detail. */
    val darkTonePercent: Int? = null
)

/** Measurements of a bounded, evenly sampled rendered preview, not the original sensor data.
 *  No claim of aesthetic quality, focus, noise, subject identity or framing correctness. */
internal object PhotoQuality {
    fun review(pixels: IntArray, width: Int, height: Int): PhotoReview? {
        require(width in 1..128 && height in 1..128 && pixels.size == width * height)
        val histogram = IntArray(256)
        val values = IntArray(pixels.size) { -1 }
        var count = 0
        var total = 0
        var dark = 0
        var bright = 0
        var clipped = 0
        var colorHighlights = 0
        var neutralSamples = 0
        val neutralWarmthHistogram = IntArray(49)
        val neutralTintHistogram = IntArray(49)
        val neutralRegions = BooleanArray(16)
        for ((index, pixel) in pixels.withIndex()) {
            // Ignore translucent pixels rather than assuming a compositing background.
            if (pixel ushr 24 != 255) continue
            val r = pixel ushr 16 and 255
            val g = pixel ushr 8 and 255
            val b = pixel and 255
            val y = (54 * r + 183 * g + 19 * b + 128) / 256
            values[index] = y
            histogram[y]++
            count++
            total += y
            if (y <= 5) dark++
            if (y >= 250) bright++
            if (maxOf(r, g, b) >= 250) clipped++
            val spread = maxOf(r, g, b) - minOf(r, g, b)
            if (maxOf(r, g, b) >= 240 && spread >= 60 && y < 230) colorHighlights++
            val warmthDelta = r - b
            val tintDelta = g - (r + b) / 2
            if (y in 48..220 && spread <= NeutralSpread && warmthDelta in -24..24 && tintDelta in -24..24) {
                neutralSamples++
                neutralWarmthHistogram[warmthDelta + 24]++
                neutralTintHistogram[tintDelta + 24]++
                val x = index % width
                val py = index / width
                neutralRegions[(py * 4 / height) * 4 + (x * 4 / width)] = true
            }
        }
        if (count < 64) return null
        fun percent(n: Int, d: Int = count) = (100.0 * n / d).roundToInt()
        fun percentile(fraction: Double): Int {
            val target = (count * fraction).roundToInt().coerceIn(1, count)
            var sum = 0
            for (i in histogram.indices) {
                sum += histogram[i]
                if (sum >= target) return i
            }
            return 255
        }
        val span = percentile(.95) - percentile(.05)
        var pairs = 0
        var edges = 0
        fun compare(a: Int, b: Int) {
            if (a < 0 || b < 0) return
            pairs++
            if (abs(a - b) >= 20) edges++
        }
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (x + 1 < width) compare(values[i], values[i + 1])
            if (y + 1 < height) compare(values[i], values[i + width])
        }
        val detail = if (width >= 32 && height >= 32 && pairs >= 256) percent(edges, pairs) else null
        val mean = (total.toDouble() / count).roundToInt()
        val black = percent(dark)
        val white = percent(bright)
        val channels = percent(clipped)
        val neutralWarmth = estimateNeutralWarmth(neutralWarmthHistogram, neutralSamples,
            count, neutralRegions)
        val neutralTint = estimateCorrection(neutralTintHistogram, neutralSamples, count,
            neutralRegions, TintChannelDelta)
        val findings = buildList {
            if (black >= 10) add("Many sampled pixels are near black. Inspect shadows; try a small exposure increase if detail matters.")
            if (white >= 10) add("Many sampled pixels are near white. Inspect highlights; reducing exposure may help remaining detail but cannot recover lost source detail.")
            if (channels >= 15 && white < 10) add("Some color channels are near their maximum. Check the RGB histogram and saturated colors.")
            if (mean <= 65 && black < 10) add("The preview is predominantly dark. Check whether the mood is intentional before changing exposure.")
            if (mean >= 195 && white < 10) add("The preview is predominantly bright. Check whether this suits the subject.")
            if (span <= 45) add("The tonal range is narrow. Consider a gentle contrast change if the image feels flat.")
            if (detail != null && detail < 3) add("Few strong local luminance transitions are visible at this sample scale. Smooth subjects and low-contrast scenes can look this way too; inspect at full resolution before drawing conclusions about focus.")
            if (neutralWarmth != null) add("Distributed low-chroma pixels show a possible mild color cast; intentional color can produce this pattern.")
            if (neutralTint != null) add("Distributed low-chroma pixels show a possible green/magenta cast; intentional color can produce this pattern.")
            if (isEmpty()) add("No strong tonal or low-detail warning from these samples. Inspect the photo at higher zoom before exporting.")
        }
        return PhotoReview(count, mean, black, white, channels, span, detail, findings,
            neutralWarmth, neutralTint, percent(colorHighlights), percent(histogram.sliceArray(6..40).sum()))
    }

    private fun estimateNeutralWarmth(
        histogram: IntArray, sampleCount: Int, totalCount: Int, regions: BooleanArray
    ): Float? {
        return estimateCorrection(histogram, sampleCount, totalCount, regions, WarmthChannelDelta)
    }

    private fun estimateCorrection(
        histogram: IntArray, sampleCount: Int, totalCount: Int, regions: BooleanArray,
        channelDelta: Float
    ): Float? {
        if (sampleCount < maxOf(MinNeutralSamples, (totalCount * MinNeutralFraction).toInt())) return null
        if (regions.count { it } < MinNeutralRegions) return null
        val target = (sampleCount - 1) / 2
        var cumulative = 0
        var median = 0
        for (index in histogram.indices) {
            cumulative += histogram[index]
            if (cumulative > target) { median = index - 24; break }
        }
        if (kotlin.math.abs(median) !in MinCastDelta..MaxCastDelta) return null
        return (-median / channelDelta).coerceIn(-MaxWarmthCorrection, MaxWarmthCorrection)
    }

    private const val NeutralSpread = 24
    private const val MinNeutralSamples = 48
    private const val MinNeutralFraction = .04
    private const val MinNeutralRegions = 4
    private const val MinCastDelta = 4
    private const val MaxCastDelta = 20
    private const val WarmthChannelDelta = 50f
    private const val TintChannelDelta = 54f
    private const val MaxWarmthCorrection = .3f
}
