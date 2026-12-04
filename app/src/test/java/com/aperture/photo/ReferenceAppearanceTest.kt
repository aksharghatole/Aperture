package com.aperture.photo

import com.aperture.photo.camera.ReferenceAppearance
import com.aperture.photo.camera.ReferenceAppearanceComparison
import com.aperture.photo.camera.ReferenceAppearancePoint
import com.aperture.photo.camera.ReferenceColorRange
import com.aperture.photo.camera.ReferenceDifference
import com.aperture.photo.imaging.Film
import com.aperture.photo.ui.previewNote
import org.junit.Assert.assertEquals
import org.junit.Test

class ReferenceAppearanceTest {
    @Test fun offersPreviewNotesOnlyWhenTheViewfinderUsesTheCleanLook() {
        val appearance = ReferenceAppearance(ReferenceDifference.HIGHER, ReferenceDifference.LOWER)
        assertEquals("Matched areas in the preview look brighter and cooler than the reference.",
            appearance.previewNote(Film.CLEAN))
        assertEquals(null, appearance.previewNote(Film.AMBER))
        assertEquals(null, ReferenceAppearance(null, null).previewNote(Film.CLEAN))
    }

    @Test fun reportsConsistentBrightnessAndColorInEitherDirection() {
        val brighter = compare { point(preview = 156f, cb = 108, cr = 144) }
        assertEquals(ReferenceAppearance(ReferenceDifference.HIGHER, ReferenceDifference.HIGHER), brighter)
        val darker = compare { point(preview = 65f, cb = 150, cr = 110) }
        assertEquals(ReferenceAppearance(ReferenceDifference.LOWER, ReferenceDifference.LOWER), darker)
    }

    @Test fun rejectsMissingColorAndBrightnessThatDependsOnTheMatrixOrRange() {
        val uncertain = compare { point(preview = 136f, refAlternate = 122f, colorAvailable = false) }
        assertEquals(ReferenceAppearance(null, null), uncertain)
        val lumaOnly = compare { point(preview = 156f, colorAvailable = false) }
        assertEquals(ReferenceAppearance(ReferenceDifference.HIGHER, null), lumaOnly)
    }

    @Test fun opposingPatchesAndClippedColorWithholdTheAffectedCues() {
        val mixed = compare { tile ->
            if (tile < 4) point(preview = 156f, cb = 108, cr = 144)
            else point(preview = 65f, cb = 150, cr = 110)
        }
        assertEquals(ReferenceAppearance(null, null), mixed)
        val clipped = compare { point(preview = 235f, cb = 108, cr = 144) }
        assertEquals(ReferenceAppearance(ReferenceDifference.HIGHER, null), clipped)
    }

    @Test fun aDifferenceConfinedToTwoQuadrantsDoesNotCreateAGlobalCue() {
        val comparison = ReferenceAppearanceComparison()
        repeat(8) { tile ->
            comparison.addTile(tile % 2, List(25) { point(preview = 156f, cb = 108, cr = 144) })
        }
        assertEquals(ReferenceAppearance(null, null), comparison.result())
    }

    private fun compare(pointForTile: (Int) -> ReferenceAppearancePoint): ReferenceAppearance {
        val comparison = ReferenceAppearanceComparison()
        repeat(8) { tile -> comparison.addTile(tile % 4, List(25) { pointForTile(tile) }) }
        return comparison.result()
    }

    private fun point(
        preview: Float, cb: Int = 128, cr: Int = 128, refAlternate: Float = 110f,
        colorAvailable: Boolean = true
    ) = ReferenceAppearancePoint(
        110f, refAlternate, preview, ReferenceColorRange.rgb(120, 120),
        if (colorAvailable) ReferenceColorRange.preview(cb, cr) else null
    )
}
