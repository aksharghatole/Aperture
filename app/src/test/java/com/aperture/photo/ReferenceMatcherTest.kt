package com.aperture.photo

import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferenceAppearance
import com.aperture.photo.camera.ReferenceColorRange
import com.aperture.photo.camera.ReferenceDifference
import com.aperture.photo.camera.ReferenceMatch
import com.aperture.photo.camera.ReferenceMatcher
import com.aperture.photo.camera.ReferencePerspective
import com.aperture.photo.camera.ReferenceRaster
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceMatcherTest {
    @Test fun usesOnlyAlignedInlierPatchesForAppearance() {
        val texture = textured(52)
        val neutral = ReferenceColorRange.rgb(96, 96)
        val warmer = ReferenceColorRange.preview(105, 150)
        val cooler = ReferenceColorRange.preview(151, 105)
        fun isOccluded(index: Int) = index % 96 < 24 && index / 96 < 24
        val refPixels = IntArray(96 * 96) { i ->
            (45f + texture.sample((i % 96 + .5f) / 96, (i / 96 + .5f) / 96) * .65f).roundToInt()
        }
        val reference = ReferenceRaster(96, 96, refPixels, colors = IntArray(refPixels.size) { neutral })
        val preview = ReferenceRaster(96, 96,
            IntArray(refPixels.size) { i -> if (isOccluded(i)) 45 else refPixels[i] + 34 },
            colors = IntArray(refPixels.size) { i -> if (isOccluded(i)) cooler else warmer })
        val result = ReferenceMatcher.match(reference, preview)
        assertTrue(result.toString(), result is ReferenceMatch.Aligned)
        assertEquals(ReferenceAppearance(ReferenceDifference.HIGHER, ReferenceDifference.HIGHER),
            (result as ReferenceMatch.Aligned).appearance)
    }

    @Test fun findsPositionAndScaleAcrossAspectRatiosAndExposureChanges() {
        val reference = textured(23, 1.25f)
        val expected = ReferenceAlignment.of(.05f, -.03f, 1.1f)
        val preview = render(reference, .9f, expected) { x, _, value ->
            (value * .8f + 20 + x * .04f).roundToInt()
        }
        val result = ReferenceMatcher.match(reference, preview)
        assertTrue(result.toString(), result is ReferenceMatch.Aligned)
        val actual = (result as ReferenceMatch.Aligned).alignment
        assertEquals(expected.x, actual.x, .025f)
        assertEquals(expected.y, actual.y, .025f)
        assertEquals(expected.scale, actual.scale, .05f)
        assertEquals(0f, actual.rotationDegrees, 1.25f)
        assertEquals(null, actual.perspective)
    }

    @Test fun appliesSmallPerspectiveCorrectionWhenMatchingDetailsSupportIt() {
        val reference = textured(61, 1.25f)
        val expected = ReferenceAlignment.of(0f, 0f, 1.1f, 0f, ReferencePerspective(.18f, -.10f))
        val preview = render(reference, 1.2f, expected) { _, _, value -> value.roundToInt() }
        val result = ReferenceMatcher.match(reference, preview)
        assertTrue(result.toString(), result is ReferenceMatch.Aligned)
        val actual = (result as ReferenceMatch.Aligned).alignment.perspective
        assertTrue(result.toString(), actual != null && actual.x > .06f && actual.y < -.02f)
    }

    @Test fun findsBothRotationDirectionsAlongWithPositionAndScaleInRectangularPreviews() {
        for ((aspect, degrees) in listOf(.7f to -7.5f, 1.5f to 8.75f)) {
            val reference = textured(23, 1.15f)
            val expected = ReferenceAlignment.of(.03f, -.02f, 1.15f, degrees)
            val preview = render(reference, aspect, expected) { _, _, value -> value.roundToInt() }
            val result = ReferenceMatcher.match(reference, preview)
            assertTrue("$degrees degrees: $result", result is ReferenceMatch.Aligned)
            val actual = (result as ReferenceMatch.Aligned).alignment
            assertEquals(expected.rotationDegrees, actual.rotationDegrees, 1.25f)
            assertEquals(expected.x, actual.x, .02f)
            assertEquals(expected.y, actual.y, .02f)
            assertEquals(expected.scale, actual.scale, .05f)
        }
    }

    @Test fun rotationOutsideSearchRangeFallsBackToManualAlignment() {
        val reference = textured(31)
        val preview = render(reference, 1f, ReferenceAlignment.of(0f, 0f, 1.2f, 12.5f)) {
            _, _, value -> value.roundToInt()
        }
        assertEquals(ReferenceMatch.Uncertain.SEARCH_LIMIT, ReferenceMatcher.match(reference, preview))
    }

    @Test fun alignsWhenOnePartOfTheSceneIsOccluded() {
        val reference = textured(43)
        val expected = ReferenceAlignment.of(-.04f, .04f, 1.1f)
        val preview = render(reference, 1f, expected) { x, y, value ->
            if (x < 32 && y < 32) 230 else value.roundToInt()
        }
        val result = ReferenceMatcher.match(reference, preview)
        assertTrue(result.toString(), result is ReferenceMatch.Aligned)
        val actual = (result as ReferenceMatch.Aligned).alignment
        assertEquals(expected.x, actual.x, .025f)
        assertEquals(expected.y, actual.y, .025f)
    }

    @Test fun withholdsLowDetailRotatedAndDifferentScenes() {
        val reference = textured(9)
        val blank = ReferenceRaster(96, 96, IntArray(96 * 96) { 128 })
        assertEquals(ReferenceMatch.Uncertain.LOW_DETAIL, ReferenceMatcher.match(reference, blank))
        val rotated = raster(1f) { u, v -> reference.sample(v, 1f - u) }
        assertTrue(ReferenceMatcher.match(reference, rotated) is ReferenceMatch.Uncertain)
        assertTrue(ReferenceMatcher.match(reference, textured(49)) is ReferenceMatch.Uncertain)
    }

    @Test fun withholdsCompetingMatchesOnRepeatedTexture() {
        val reference = raster(1.5f) { u, v ->
            (128 + 45 * sin(2 * PI * u * 18.75) + 45 * sin(2 * PI * v * 8)).toFloat()
        }
        val preview = render(reference, 1f, ReferenceAlignment.Centered) { _, _, value -> value.roundToInt() }
        assertEquals(ReferenceMatch.Uncertain.AMBIGUOUS, ReferenceMatcher.match(reference, preview))
    }

    private fun textured(seed: Int, aspect: Float = 1f): ReferenceRaster {
        val random = Random(seed)
        val pixels = IntArray(20 * 20) { random.nextInt(25, 232) }
        val anchors = ReferenceRaster(20, 20, pixels)
        return raster(aspect) { u, v -> anchors.sample(u, v) }
    }

    private fun raster(aspect: Float, pixel: (u: Float, v: Float) -> Float): ReferenceRaster =
        ReferenceRaster(96, 96, IntArray(96 * 96) { i ->
            pixel((i % 96 + .5f) / 96, (i / 96 + .5f) / 96).roundToInt()
        }, aspect)

    private fun render(
        reference: ReferenceRaster, aspect: Float, alignment: ReferenceAlignment,
        pixel: (x: Int, y: Int, value: Float) -> Int
    ): ReferenceRaster {
        val width = maxOf(aspect, reference.aspect) * alignment.scale
        val height = maxOf(1f, aspect / reference.aspect) * alignment.scale
        val angle = alignment.rotationDegrees * PI / 180
        val cosine = cos(angle).toFloat()
        val sine = sin(angle).toFloat()
        return raster(aspect) { u, v ->
            val dx = (u - .5f - alignment.x) * aspect
            val dy = v - .5f - alignment.y
            val projectedX = (cosine * dx + sine * dy) / width
            val projectedY = (-sine * dx + cosine * dy) / height
            val perspective = alignment.perspective
            val denominator = if (perspective == null) 1f
                else 1f - perspective.x * projectedX - perspective.y * projectedY
            val x = projectedX / denominator + .5f
            val y = projectedY / denominator + .5f
            val luma = if (x in 0f..1f && y in 0f..1f) reference.sample(x, y) else 110f
            pixel((u * 96).toInt(), (v * 96).toInt(), luma).toFloat()
        }
    }
}
