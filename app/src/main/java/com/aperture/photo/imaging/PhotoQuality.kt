package com.aperture.photo.imaging

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PhotoReview(
    val sampleCount: Int, val meanLuma: Int, val nearBlackPercent: Int,
    val nearWhitePercent: Int, val channelClippingPercent: Int,
    val tonalSpan: Int, val detailPercent: Int?, val findings: List<String>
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
        val findings = buildList {
            if (black >= 10) add("Many sampled pixels are near black. Inspect shadows; try a small exposure increase if detail matters.")
            if (white >= 10) add("Many sampled pixels are near white. Inspect highlights; reducing exposure may help remaining detail but cannot recover lost source detail.")
            if (channels >= 15 && white < 10) add("Some color channels are near their maximum. Check the RGB histogram and saturated colors.")
            if (mean <= 65 && black < 10) add("The preview is predominantly dark. Check whether the mood is intentional before changing exposure.")
            if (mean >= 195 && white < 10) add("The preview is predominantly bright. Check whether this suits the subject.")
            if (span <= 45) add("The tonal range is narrow. Consider a gentle contrast change if the image feels flat.")
            if (detail != null && detail < 3) add("Few strong transitions are visible at this sample scale. Zoom in to inspect focus; smooth subjects and intentional softness can also produce this result.")
            if (isEmpty()) add("No strong tonal or low-detail warning from these samples. Inspect the photo at higher zoom before exporting.")
        }
        return PhotoReview(count, mean, black, white, channels, span, detail, findings)
    }
}
