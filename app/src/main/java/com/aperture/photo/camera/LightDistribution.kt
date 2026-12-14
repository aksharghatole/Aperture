package com.aperture.photo.camera

import kotlin.math.abs

enum class BrightRegion { LEFT, RIGHT, TOP, BOTTOM }

/** Spatial luma evidence, not a claim about physical light-source direction. */
data class LightDistribution(val horizontalDelta: Float, val verticalDelta: Float) {
    val dominantBrightRegion: BrightRegion?
        get() {
            val h = abs(horizontalDelta)
            val v = abs(verticalDelta)
            if (maxOf(h, v) < 35f || abs(h - v) < 12f) return null
            return if (h > v) {
                if (horizontalDelta > 0) BrightRegion.RIGHT else BrightRegion.LEFT
            } else {
                if (verticalDelta > 0) BrightRegion.BOTTOM else BrightRegion.TOP
            }
        }

    companion object {
        fun measure(samples: IntArray, width: Int, height: Int): LightDistribution? {
            if (width < 3 || height < 3 || width.toLong() * height != samples.size.toLong()) return null
            val halfW = width / 2
            val halfH = height / 2
            var left = 0L
            var right = 0L
            var top = 0L
            var bottom = 0L
            for (y in 0 until height) for (x in 0 until width) {
                val luma = samples[y * width + x]
                if (luma !in 0..255) return null
                if (x < halfW) left += luma
                if (x >= width - halfW) right += luma
                if (y < halfH) top += luma
                if (y >= height - halfH) bottom += luma
            }
            return LightDistribution(
                (right - left).toFloat() / (halfW.toLong() * height),
                (bottom - top).toFloat() / (halfH.toLong() * width)
            )
        }
    }
}
