package com.aperture.photo.imaging

import kotlin.math.pow
import kotlin.math.roundToInt

data class LocalAdjustment(val mask: LocalMask, val exposure: Float = 0f,
    val contrast: Float = 0f, val saturation: Float = 0f) {
    init {
        require(exposure in -2f..2f && contrast in -0.7f..1f && saturation in -1f..1f)
    }
    internal val neutral get() = exposure == 0f && contrast == 0f && saturation == 0f
    private val gain = 2f.pow(exposure) * (1f + contrast)
    private val offset = -128f * contrast

    internal fun apply(pixel: Int, x: Float, y: Float): Int {
        if (neutral) return pixel
        val w = mask.weight(x, y)
        if (w == 0f) return pixel
        val r = (pixel ushr 16 and 255).toFloat()
        val g = (pixel ushr 8 and 255).toFloat()
        val b = (pixel and 255).toFloat()
        val gray = .2126f * r + .7152f * g + .0722f * b
        fun channel(v: Float): Int {
            val adjusted = ((v + (v - gray) * saturation) * gain + offset).coerceIn(0f, 255f)
            return (v + (adjusted - v) * w).roundToInt().coerceIn(0, 255)
        }
        return (pixel and 0xff000000.toInt()) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }
}
