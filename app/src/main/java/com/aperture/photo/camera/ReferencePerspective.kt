package com.aperture.photo.camera

import kotlin.math.abs

/** A small projective warp around the reference image center, in image coordinates. */
internal data class ReferencePerspective(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && y.isFinite() && abs(x) <= MaxComponent && abs(y) <= MaxComponent)
    }

    fun forwardFactor(centeredX: Float, centeredY: Float): Float =
        1f / (1f + x * centeredX + y * centeredY)

    fun inverseFactor(centeredX: Float, centeredY: Float): Float =
        1f / (1f - x * centeredX - y * centeredY)

    companion object { const val MaxComponent = .18f }
}

/** Fit on alternating tiles and require an improvement in the remaining tiles. */
internal object ReferencePerspectiveFit {
    fun refine(
        baseline: FloatArray,
        measureScores: (ReferencePerspective, FloatArray) -> Unit
    ): ReferencePerspective? {
        require(baseline.size == 16)
        val fittingTiles = baseline.indices.filter { baseline[it].isFinite() && ((it % 4 + it / 4) % 2 == 0) }
        val heldOutTiles = baseline.indices.filter { baseline[it].isFinite() && ((it % 4 + it / 4) % 2 == 1) }
        if (fittingTiles.size < 4 || heldOutTiles.size < 4) return null

        val trial = FloatArray(baseline.size)
        var best: ReferencePerspective? = null
        var bestGain = 0f
        fun tryCorrection(x: Float, y: Float) {
            if (abs(x) > ReferencePerspective.MaxComponent || abs(y) > ReferencePerspective.MaxComponent) return
            val correction = ReferencePerspective(x, y)
            measureScores(correction, trial)
            val gain = gain(baseline, trial, fittingTiles)
            if (gain > bestGain) {
                bestGain = gain
                best = correction
            }
        }
        for (y in -3..3) for (x in -3..3) tryCorrection(x * .06f, y * .06f)
        val seed = best ?: return null
        for (y in -2..2) for (x in -2..2) tryCorrection(seed.x + x * .02f, seed.y + y * .02f)
        val candidate = best ?: return null
        if (bestGain < MinGain) return null
        measureScores(candidate, trial)
        if (gain(baseline, trial, heldOutTiles) < MinGain) return null

        var improved = 0
        var worse = 0
        var regions = 0
        for (tile in baseline.indices) {
            val change = trial[tile] - baseline[tile]
            if (change >= MinGain) {
                improved++
                val quadrant = (tile % 4) / 2 + (tile / 4) / 2 * 2
                regions = regions or (1 shl quadrant)
            } else if (change < -.10f) worse++
        }
        return candidate.takeIf { improved >= 5 && worse <= 1 && Integer.bitCount(regions) >= 3 }
    }

    private fun gain(before: FloatArray, after: FloatArray, tiles: List<Int>): Float {
        var sum = 0f
        for (tile in tiles) sum += after[tile] - before[tile]
        return sum / tiles.size
    }

    private const val MinGain = .045f
}
