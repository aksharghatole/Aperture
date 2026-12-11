package com.aperture.photo.imaging

import kotlin.math.sqrt

/** Coordinates are normalized to the rendered image. Feather is a fraction of mask extent. */
internal sealed interface LocalMask {
    fun weight(x: Float, y: Float): Float

    data class Radial(val centerX: Float, val centerY: Float, val radiusX: Float,
        val radiusY: Float, val feather: Float = .5f, val inverted: Boolean = false) : LocalMask {
        init {
            require(centerX in 0f..1f && centerY in 0f..1f)
            require(radiusX in .001f..2f && radiusY in .001f..2f && feather in .001f..1f)
        }
        override fun weight(x: Float, y: Float): Float {
            val dx = (x - centerX) / radiusX
            val dy = (y - centerY) / radiusY
            val w = smooth((1f - sqrt(dx * dx + dy * dy)) / feather)
            return if (inverted) 1f - w else w
        }
    }

    /** Full strength at start, zero at end, with constant strength beyond either endpoint. */
    data class Linear(val startX: Float, val startY: Float, val endX: Float,
        val endY: Float, val inverted: Boolean = false) : LocalMask {
        private val dx = endX - startX
        private val dy = endY - startY
        private val lengthSquared = dx * dx + dy * dy
        init {
            require(listOf(startX, startY, endX, endY).all { it in 0f..1f })
            require(lengthSquared >= .000001f)
        }
        override fun weight(x: Float, y: Float): Float {
            val w = smooth(1f - ((x - startX) * dx + (y - startY) * dy) / lengthSquared)
            return if (inverted) 1f - w else w
        }
    }
}

private fun smooth(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
