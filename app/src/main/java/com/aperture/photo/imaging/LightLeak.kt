package com.aperture.photo.imaging

import kotlin.math.roundToInt

enum class LeakEdge { LEFT, RIGHT, TOP, BOTTOM }

/** Normalized, resolution-independent warm light exposure. */
data class LightLeak(val intensity: Float = 0f, val edge: LeakEdge = LeakEdge.LEFT,
    val spread: Float = .45f) {
    init { require(intensity in 0f..1f && spread in .05f..1f) }

    internal fun apply(pixel: Int, x: Float, y: Float): Int {
        if (intensity == 0f) return pixel
        val distance = when (edge) {
            LeakEdge.LEFT -> x
            LeakEdge.RIGHT -> 1f - x
            LeakEdge.TOP -> y
            LeakEdge.BOTTOM -> 1f - y
        }
        val along = if (edge == LeakEdge.LEFT || edge == LeakEdge.RIGHT) y else x
        val t = (1f - distance / spread).coerceIn(0f, 1f)
        val weight = intensity * t * t * (3f - 2f * t) * (.65f + .35f * (1f - kotlin.math.abs(2f * along - 1f)))
        if (weight == 0f) return pixel
        fun channel(shift: Int, strength: Float): Int {
            val original = pixel ushr shift and 255
            return (original + (255 - original) * weight * strength).roundToInt().coerceIn(0, 255)
        }
        return (pixel and 0xff000000.toInt()) or (channel(16, .95f) shl 16) or
            (channel(8, .45f) shl 8) or channel(0, .12f)
    }
}
