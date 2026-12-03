package com.aperture.photo.imaging

import kotlin.math.abs

/** Streaming 3x3 edge-aware smoothing. It reduces fine variation and may soften texture. */
internal object DenoiseEffect {
    fun apply(
        width: Int,
        height: Int,
        amount: Float,
        readRow: (y: Int, row: IntArray) -> Unit,
        writeRow: (y: Int, row: IntArray) -> Unit
    ) {
        require(width > 0 && height > 0)
        val strength = amount.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        if (strength == 0f) {
            val row = IntArray(width)
            for (y in 0 until height) {
                readRow(y, row)
                writeRow(y, row)
            }
            return
        }

        var above = IntArray(width)
        var center = IntArray(width)
        var below = IntArray(width)
        val filtered = IntArray(width)
        readRow(0, above)
        center = above.copyOf()
        if (height == 1) {
            below = center.copyOf()
        } else {
            readRow(1, below)
        }
        val threshold = 6f + strength * 48f
        for (y in 0 until height) {
            for (x in 0 until width) {
                filtered[x] = filterPixel(x, width, above, center, below, threshold)
            }
            writeRow(y, filtered)
            if (y + 1 < height) {
                val recycled = above
                above = center
                center = below
                below = recycled
                readRow((y + 2).coerceAtMost(height - 1), below)
            }
        }
    }

    private fun filterPixel(
        x: Int, width: Int, above: IntArray, center: IntArray, below: IntArray, threshold: Float
    ): Int {
        val source = center[x]
        val centerRed = source ushr 16 and 255
        val centerGreen = source ushr 8 and 255
        val centerBlue = source and 255
        var redTotal = centerRed * CenterWeight
        var greenTotal = centerGreen * CenterWeight
        var blueTotal = centerBlue * CenterWeight
        var weightTotal = CenterWeight
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val row = when (dy) { -1 -> above; 0 -> center; else -> below }
            val sample = row[(x + dx).coerceIn(0, width - 1)]
            val red = sample ushr 16 and 255
            val green = sample ushr 8 and 255
            val blue = sample and 255
            val difference = maxOf(abs(red - centerRed), abs(green - centerGreen), abs(blue - centerBlue))
            val rangeWeight = (1f - difference / threshold).coerceAtLeast(0f)
            val spatialWeight = if (dx == 0 || dy == 0) CardinalWeight else DiagonalWeight
            val weight = spatialWeight * rangeWeight
            redTotal += red * weight
            greenTotal += green * weight
            blueTotal += blue * weight
            weightTotal += weight
        }
        val alpha = source ushr 24 and 255
        return (alpha shl 24) or
            ((redTotal / weightTotal).toInt().coerceIn(0, 255) shl 16) or
            ((greenTotal / weightTotal).toInt().coerceIn(0, 255) shl 8) or
            (blueTotal / weightTotal).toInt().coerceIn(0, 255)
    }

    private const val CenterWeight = 4f
    private const val CardinalWeight = 2f
    private const val DiagonalWeight = 1f
}
