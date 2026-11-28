package com.aperture.photo.imaging

import kotlin.math.abs
import kotlin.math.sqrt

/** Coarse luminance pattern is only a similarity gate, not duplicate or subject recognition. */
internal data class ShotEvidence(val aspect: Double, val grid: List<Int>, val review: PhotoReview)
internal object BestShot {
    const val MaxPhotos = 6
    const val GridSide = 8
    private const val GridSize = GridSide * GridSide

    fun comparable(a: ShotEvidence, b: ShotEvidence): Boolean {
        if (!a.aspect.isFinite() || !b.aspect.isFinite() || a.aspect <= 0 || b.aspect <= 0 ||
            maxOf(a.aspect, b.aspect) / minOf(a.aspect, b.aspect) > 1.12 ||
            a.grid.size != GridSize || b.grid.size != GridSize ||
            a.grid.any { it !in 0..255 } || b.grid.any { it !in 0..255 }) return false
        val meanA = a.grid.average()
        val meanB = b.grid.average()
        var aa = 0.0
        var bb = 0.0
        var ab = 0.0
        for (i in a.grid.indices) {
            val x = a.grid[i] - meanA
            val y = b.grid[i] - meanB
            aa += x * x
            bb += y * y
            ab += x * y
        }
        // Flat patterns are ambiguous, even if their average brightness matches.
        if (aa / GridSize < 100 || bb / GridSize < 100) return false
        return ab / sqrt(aa * bb) >= .90
    }

    /** Return a unique candidate only if it dominates each comparable alternative on extremes. */
    fun recommend(shots: List<ShotEvidence?>): Int? {
        if (shots.size !in 2..MaxPhotos || shots.any { it == null }) return null
        val valid = shots.filterNotNull()
        for (i in valid.indices) for (j in i + 1 until valid.size)
            if (!comparable(valid[i], valid[j])) return null
        return valid.indices.singleOrNull { i ->
            val a = valid[i].review
            if (a.sampleCount < 1024 || a.tonalSpan < 25 || a.nearBlackPercent + a.nearWhitePercent >= 90)
                return@singleOrNull false
            valid.indices.filter { it != i }.all { j ->
                val b = valid[j].review
                b.sampleCount >= 1024 &&
                    a.nearBlackPercent <= b.nearBlackPercent &&
                    a.nearWhitePercent <= b.nearWhitePercent &&
                    a.channelClippingPercent <= b.channelClippingPercent + 2 &&
                    a.nearBlackPercent + a.nearWhitePercent + 5 <= b.nearBlackPercent + b.nearWhitePercent
            }
        }
    }
}
