package com.aperture.photo.camera

import kotlin.math.abs
import kotlin.math.sqrt

/** Small upright grayscale snapshot. The aspect ratio describes the original image or crop. */
internal class ReferenceRaster(
    val width: Int,
    val height: Int,
    private val pixels: IntArray,
    val aspect: Float = width.toFloat() / height,
    private val colors: IntArray? = null,
    private val alternateLuma: IntArray? = null
) {
    init {
        require(width in 1..MaxEdge && height in 1..MaxEdge && pixels.size == width * height)
        require(aspect.isFinite() && aspect > 0f)
        require(colors == null || colors.size == pixels.size)
        require(alternateLuma == null || alternateLuma.size == pixels.size)
    }

    fun colorAt(u: Float, v: Float): Int? {
        val x = (u * width).toInt().coerceIn(0, width - 1)
        val y = (v * height).toInt().coerceIn(0, height - 1)
        return colors?.get(y * width + x)
    }

    fun sample(u: Float, v: Float): Float = samplePlane(pixels, u, v)

    fun sampleAlternateLuma(u: Float, v: Float): Float = samplePlane(alternateLuma ?: pixels, u, v)

    private fun samplePlane(plane: IntArray, u: Float, v: Float): Float {
        val x = (u * width - .5f).coerceIn(0f, width - 1f)
        val y = (v * height - .5f).coerceIn(0f, height - 1f)
        val left = x.toInt()
        val top = y.toInt()
        val right = (left + 1).coerceAtMost(width - 1)
        val bottom = (top + 1).coerceAtMost(height - 1)
        val upper = plane[top * width + left] * (1f - (x - left)) + plane[top * width + right] * (x - left)
        val lower = plane[bottom * width + left] * (1f - (x - left)) + plane[bottom * width + right] * (x - left)
        return upper * (1f - (y - top)) + lower * (y - top)
    }

    companion object { const val MaxEdge = 128 }
}

internal sealed interface ReferenceMatch {
    data class Aligned(val alignment: ReferenceAlignment, val appearance: ReferenceAppearance) : ReferenceMatch
    enum class Uncertain : ReferenceMatch { LOW_DETAIL, WEAK, AMBIGUOUS, SEARCH_LIMIT }
}

/** Searches modest 2D translations, uniform scale and rotation using local luminance. */
internal object ReferenceMatcher {
    private data class Tile(val x: Int, val y: Int, val pattern: FloatArray)
    private data class Candidate(
        val x: Float, val y: Float, val scale: Float, val degrees: Float, val score: Float, val supported: Boolean
    )

    fun match(reference: ReferenceRaster, preview: ReferenceRaster, checkCancelled: () -> Unit = {}): ReferenceMatch {
        val tiles = (0 until 4).flatMap { y ->
            (0 until 4).mapNotNull { x ->
                val pattern = FloatArray(PointsPerTile) { i -> preview.sample(coordinate(x, i % 5), coordinate(y, i / 5)) }
                if (normalize(pattern)) Tile(x, y, pattern) else null
            }
        }
        if (tiles.size < MinTiles || !distributed(tiles)) return ReferenceMatch.Uncertain.LOW_DETAIL

        // Match the centered cover transform used by the ghost overlay.
        val refWidth = maxOf(preview.aspect, reference.aspect)
        val refHeight = maxOf(1f, preview.aspect / reference.aspect)
        val patch = FloatArray(PointsPerTile)
        val refUs = FloatArray(PointsPerTile)
        val refVs = FloatArray(PointsPerTile)
        fun evaluate(
            x: Float, y: Float, scale: Float, degrees: Float,
            perspective: ReferencePerspective? = null,
            appearance: ReferenceAppearanceComparison? = null,
            tileScores: FloatArray? = null
        ): Candidate {
            checkCancelled()
            val width = refWidth * scale
            val height = refHeight * scale
            val rotation = ScreenRotation(-degrees)
            val duDx = rotation.cosine * preview.aspect / width
            val duDy = -rotation.sine / width
            val dvDx = rotation.sine * preview.aspect / height
            val dvDy = rotation.cosine / height
            var total = 0f
            var inliers = 0
            var regions = 0
            tileScores?.fill(Float.NaN)
            tileLoop@ for (tile in tiles) {
                val tileIndex = tile.y * 4 + tile.x
                tileScores?.set(tileIndex, 0f)
                for (i in patch.indices) {
                    val dx = coordinate(tile.x, i % 5) - .5f - x
                    val dy = coordinate(tile.y, i / 5) - .5f - y
                    val centeredX = duDx * dx + duDy * dy
                    val centeredY = dvDx * dx + dvDy * dy
                    val factor = perspective?.inverseFactor(centeredX, centeredY) ?: 1f
                    if (factor <= 0f || !factor.isFinite()) continue@tileLoop
                    val u = .5f + centeredX * factor
                    val v = .5f + centeredY * factor
                    if (u !in 0f..1f || v !in 0f..1f) continue@tileLoop
                    patch[i] = reference.sample(u, v)
                    if (appearance != null) {
                        refUs[i] = u
                        refVs[i] = v
                    }
                }
                if (!normalize(patch)) continue
                val correlation = patch.indices.fold(0f) { sum, i -> sum + patch[i] * tile.pattern[i] }
                val score = ((correlation - .35f) / .65f).coerceIn(0f, 1f)
                total += score
                tileScores?.set(tileIndex, score)
                if (correlation >= .80f) {
                    inliers++
                    val region = quadrant(tile)
                    regions = regions or (1 shl region)
                    appearance?.addTile(region, List(PointsPerTile) { i ->
                        val u = coordinate(tile.x, i % 5)
                        val v = coordinate(tile.y, i / 5)
                        ReferenceAppearancePoint(
                            reference.sample(refUs[i], refVs[i]), reference.sampleAlternateLuma(refUs[i], refVs[i]),
                            preview.sample(u, v),
                            reference.colorAt(refUs[i], refVs[i]), preview.colorAt(u, v)
                        )
                    })
                }
            }
            return Candidate(x, y, scale, degrees, total / tiles.size,
                inliers >= MinTiles && Integer.bitCount(regions) >= 3)
        }

        val coarse = buildList {
            for (a in -2..2) for (s in -2..2) for (y in -4..4) for (x in -4..4) {
                add(evaluate(x * .04f, y * .04f, 1f + s * .1f, a * 5f))
            }
        }
        val seed = coarse.maxBy { it.score }
        var best = seed
        for (a in -2..2) for (s in -2..2) for (y in -2..2) for (x in -2..2) {
            val candidate = evaluate(seed.x + x * .01f, seed.y + y * .01f,
                seed.scale + s * .025f, seed.degrees + a * 1.25f)
            if (candidate.score > best.score) best = candidate
        }
        if (!best.supported || best.score < .60f) return ReferenceMatch.Uncertain.WEAK
        if (abs(best.x) > .16f || abs(best.y) > .16f || best.scale !in .80f..1.20f ||
            abs(best.degrees) > MaxMatchDegrees) {
            return ReferenceMatch.Uncertain.SEARCH_LIMIT
        }
        if (coarse.any {
                (abs(it.x - best.x) >= .08f || abs(it.y - best.y) >= .08f ||
                    abs(it.scale - best.scale) >= .15f || abs(it.degrees - best.degrees) >= MaxMatchDegrees) &&
                    it.score >= best.score - .09f
            }) return ReferenceMatch.Uncertain.AMBIGUOUS
        val appearance = ReferenceAppearanceComparison()
        val baseline = FloatArray(16)
        evaluate(best.x, best.y, best.scale, best.degrees, tileScores = baseline)
        val perspective = ReferencePerspectiveFit.refine(baseline) { correction, scores ->
            evaluate(best.x, best.y, best.scale, best.degrees, correction, tileScores = scores)
        }?.takeIf { correction ->
            val candidate = evaluate(best.x, best.y, best.scale, best.degrees, correction)
            candidate.supported && candidate.score >= .60f
        }
        evaluate(best.x, best.y, best.scale, best.degrees, perspective, appearance)
        return ReferenceMatch.Aligned(
            ReferenceAlignment.of(best.x, best.y, best.scale, best.degrees, perspective), appearance.result()
        )
    }

    private fun coordinate(tile: Int, point: Int) = (tile * 5 + point + .5f) / 20f
    private fun quadrant(tile: Tile) = tile.x / 2 + (tile.y / 2) * 2
    private fun distributed(tiles: List<Tile>) = tiles.map(::quadrant).distinct().size >= 3

    private fun normalize(pattern: FloatArray): Boolean {
        val mean = pattern.average().toFloat()
        var energy = 0f
        for (index in pattern.indices) {
            pattern[index] -= mean
            energy += pattern[index] * pattern[index]
        }
        if (!energy.isFinite() || energy < pattern.size * 64f) return false
        val length = sqrt(energy)
        for (index in pattern.indices) pattern[index] /= length
        return true
    }

    private const val PointsPerTile = 25
    private const val MinTiles = 7
    const val MaxMatchDegrees = 10f
}
