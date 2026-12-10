package com.aperture.photo.imaging

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class HueBand(val center: Float) {
    RED(0f), ORANGE(30f), YELLOW(60f), GREEN(120f),
    CYAN(180f), BLUE(240f), PURPLE(280f), MAGENTA(320f)
}

internal data class HslAdjustment(val hue: Float = 0f, val saturation: Float = 0f, val luminance: Float = 0f) {
    init {
        require(hue.isFinite() && hue in -1f..1f)
        require(saturation.isFinite() && saturation in -1f..1f)
        require(luminance.isFinite() && luminance in -1f..1f)
    }
}

/** Selective HSL grading in sRGB, preserving alpha and neutral pixels. */
internal class HslAdjustments(adjustments: Map<HueBand, HslAdjustment>) {
    private val active = adjustments.filterValues { it != HslAdjustment() }.toList()

    fun apply(pixel: Int): Int {
        if (active.isEmpty()) return pixel
        val r = (pixel ushr 16 and 255) / 255f
        val g = (pixel ushr 8 and 255) / 255f
        val b = (pixel and 255) / 255f
        val hi = maxOf(r, g, b)
        val lo = minOf(r, g, b)
        val delta = hi - lo
        if (delta == 0f) return pixel
        val l = (hi + lo) / 2f
        val s = delta / (1f - abs(2f * l - 1f))
        val h = wrap(60f * when (hi) {
            r -> (g - b) / delta
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        })
        var dh = 0f
        var ds = 0f
        var dl = 0f
        var total = 0f
        for ((band, adjustment) in active) {
            val distance = abs(h - band.center)
            val weight = (1f - minOf(distance, 360f - distance) / 30f).coerceIn(0f, 1f)
            dh += adjustment.hue * weight
            ds += adjustment.saturation * weight
            dl += adjustment.luminance * weight
            total += weight
        }
        if (total == 0f) return pixel
        val divisor = maxOf(1f, total)
        val hue = wrap(h + 30f * dh / divisor)
        val sat = (s + ds / divisor * if (ds >= 0f) (1f - s) else s).coerceIn(0f, 1f)
        val light = (l + dl / divisor * if (dl >= 0f) (1f - l) else l).coerceIn(0f, 1f)
        val chroma = (1f - abs(2f * light - 1f)) * sat
        val x = chroma * (1f - abs(hue / 60f % 2f - 1f))
        val m = light - chroma / 2f
        fun channel(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
        val sector = (hue / 60f).toInt()
        val red = channel(when (sector) { 0, 5 -> chroma; 1, 4 -> x; else -> 0f })
        val green = channel(when (sector) { 1, 2 -> chroma; 0, 3 -> x; else -> 0f })
        val blue = channel(when (sector) { 3, 4 -> chroma; 2, 5 -> x; else -> 0f })
        return (pixel and 0xff000000.toInt()) or (red shl 16) or (green shl 8) or blue
    }

    private fun wrap(hue: Float) = (hue % 360f + 360f) % 360f
}
