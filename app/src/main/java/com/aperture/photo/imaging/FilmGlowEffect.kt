package com.aperture.photo.imaging

import kotlin.math.roundToInt

/** Diffuses highlight energy on a small raster, then composites it over source scanlines. */
internal object FilmGlowEffect {
    private const val MaxGridEdge = 192
    private const val HighlightThreshold = 176

    fun workspaceBytes(width: Int, height: Int, bloom: Float, halation: Float): Long {
        if (bloom <= 0f && halation <= 0f) return 0L
        val grid = gridSize(width, height)
        val results = if (bloom > 0f && halation > 0f) 2 else 1
        // Highlight energy, shared blur scratch, result maps, one pixel row and horizontal lookup.
        return 4L * ((2 + results) * grid.width * grid.height + 3L * width + grid.width + grid.height)
    }

    fun apply(
        width: Int, height: Int, bloom: Float, halation: Float,
        readRow: (Int, IntArray) -> Unit, writeRow: (Int, IntArray) -> Unit
    ) {
        if (bloom <= 0f && halation <= 0f) return
        val grid = gridSize(width, height)
        val row = IntArray(width)
        val cellX = IntArray(width) { x -> (x.toLong() * grid.width / width).toInt() }
        val energy = FloatArray(grid.width * grid.height)
        for (y in 0 until height) {
            readRow(y, row)
            val start = (y.toLong() * grid.height / height).toInt() * grid.width
            for (x in 0 until width) {
                val pixel = row[x]
                val alpha = pixel ushr 24
                val luma = (54 * (pixel ushr 16 and 255) + 183 * (pixel ushr 8 and 255) + 19 * (pixel and 255)) shr 8
                if (luma > HighlightThreshold && alpha != 0) {
                    val highlight = (luma - HighlightThreshold) / (255f - HighlightThreshold)
                    energy[start + cellX[x]] += highlight * highlight * (alpha / 255f)
                }
            }
        }
        if (energy.none { it > 0f }) return

        val binWidths = binSizes(width, grid.width)
        val binHeights = binSizes(height, grid.height)
        for (y in 0 until grid.height) for (x in 0 until grid.width) {
            val index = y * grid.width + x
            energy[index] /= binWidths[x].toFloat() * binHeights[y]
        }
        val scratch = FloatArray(energy.size)
        val bloomMap = if (bloom > 0f) diffuse(energy, scratch, grid, radiusFraction = .024f) else null
        val halationMap = if (halation > 0f) diffuse(energy, scratch, grid, radiusFraction = .010f) else null
        val bloomStrength = .70f * bloom.coerceIn(0f, 1f)
        val halationStrength = .85f * halation.coerceIn(0f, 1f)

        val fractionX = FloatArray(width) { x ->
            val position = gridPosition(x, width, grid.width)
            cellX[x] = position.toInt()
            position - cellX[x]
        }
        for (y in 0 until height) {
            val positionY = gridPosition(y, height, grid.height)
            val top = positionY.toInt()
            val bottom = (top + 1).coerceAtMost(grid.height - 1)
            val topStart = top * grid.width
            val bottomStart = bottom * grid.width
            val fractionY = positionY - top
            var rowChanged = false
            readRow(y, row)
            for (x in 0 until width) {
                val pixel = row[x]
                if (pixel ushr 24 == 0) continue
                val left = cellX[x]
                val right = (left + 1).coerceAtMost(grid.width - 1)
                val upperLeft = topStart + left
                val upperRight = topStart + right
                val lowerLeft = bottomStart + left
                val lowerRight = bottomStart + right
                val neutral = if (bloomMap == null) 0f else bloomStrength * interpolate(
                    bloomMap, upperLeft, upperRight, lowerLeft, lowerRight, fractionX[x], fractionY)
                val warm = if (halationMap == null) 0f else halationStrength * interpolate(
                    halationMap, upperLeft, upperRight, lowerLeft, lowerRight, fractionX[x], fractionY)
                if (neutral <= 0f && warm <= 0f) continue
                val warmOverBloom = warm * (1f - neutral)
                val red = screen(pixel ushr 16 and 255, neutral + warmOverBloom)
                val green = screen(pixel ushr 8 and 255, neutral + warmOverBloom * .24f)
                val blue = screen(pixel and 255, neutral + warmOverBloom * .04f)
                val adjusted = (pixel and (255 shl 24)) or (red shl 16) or (green shl 8) or blue
                if (pixel != adjusted) {
                    row[x] = adjusted
                    rowChanged = true
                }
            }
            if (rowChanged) writeRow(y, row)
        }
    }

    private fun gridSize(width: Int, height: Int): ImageSize {
        val longest = maxOf(width, height)
        val edge = minOf(longest, MaxGridEdge)
        return ImageSize(((width.toLong() * edge + longest - 1) / longest).toInt(),
            ((height.toLong() * edge + longest - 1) / longest).toInt())
    }

    private fun binSizes(length: Int, cells: Int): IntArray {
        var start = 0
        return IntArray(cells) { cell ->
            val end = (((cell + 1L) * length + cells - 1) / cells).toInt()
            (end - start).also { start = end }
        }
    }

    private fun gridPosition(pixel: Int, length: Int, cells: Int): Float =
        ((pixel + .5f) * cells / length - .5f).coerceIn(0f, (cells - 1).toFloat())

    private fun interpolate(
        map: FloatArray, upperLeft: Int, upperRight: Int, lowerLeft: Int, lowerRight: Int, x: Float, y: Float
    ): Float {
        val top = map[upperLeft] + (map[upperRight] - map[upperLeft]) * x
        val bottom = map[lowerLeft] + (map[lowerRight] - map[lowerLeft]) * x
        return top + (bottom - top) * y
    }

    private fun screen(channel: Int, light: Float): Int = channel + ((255 - channel) * light).roundToInt()

    private fun diffuse(energy: FloatArray, scratch: FloatArray, grid: ImageSize, radiusFraction: Float): FloatArray {
        val radius = (grid.longest * radiusFraction).roundToInt().coerceAtLeast(1)
        val result = FloatArray(energy.size)
        // Two separable box passes give a soft falloff with constant work per grid cell.
        for (source in listOf(energy, result)) {
            blurLines(source, scratch, grid.height, grid.width, grid.width, 1, radius)
            blurLines(scratch, result, grid.width, grid.height, 1, grid.width, radius)
        }
        return result
    }

    private fun blurLines(
        source: FloatArray, target: FloatArray, lines: Int, length: Int, lineStride: Int, step: Int, radius: Int
    ) {
        for (line in 0 until lines) {
            val start = line * lineStride
            var first = 0
            var last = radius.coerceAtMost(length - 1)
            var sum = 0f
            for (i in first..last) sum += source[start + i * step]
            for (i in 0 until length) {
                target[start + i * step] = (sum / (last - first + 1)).coerceIn(0f, 1f)
                if (i >= radius) {
                    sum -= source[start + first * step]
                    first++
                }
                if (last < length - 1) {
                    last++
                    sum += source[start + last * step]
                }
            }
        }
    }
}
