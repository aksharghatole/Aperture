package com.aperture.photo

import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferencePerspective
import com.aperture.photo.camera.ReferencePerspectiveFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReferencePerspectiveTest {
    @Test fun projectionRoundTripsCornerCoordinates() {
        val perspective = ReferencePerspective(.18f, -.12f)
        val x = .5f
        val y = -.5f
        val forward = perspective.forwardFactor(x, y)
        val inverse = perspective.inverseFactor(x * forward, y * forward)
        assertEquals(x, x * forward * inverse, .00001f)
        assertEquals(y, y * forward * inverse, .00001f)
    }

    @Test fun holdsBackPerspectiveWhenOnlyFittingTilesImprove() {
        assertNull(ReferencePerspectiveFit.refine(FloatArray(16) { .7f }) { correction, scores ->
            for (index in scores.indices) {
                val fits = (index % 4 + index / 4) % 2 == 0
                scores[index] = if (fits) .7f + correction.x else .7f
            }
        })
    }

    @Test fun requiresImprovementsAcrossSeveralQuadrants() {
        assertNull(ReferencePerspectiveFit.refine(FloatArray(16) { .7f }) { correction, scores ->
            for (index in scores.indices) {
                val topHalf = index / 4 < 2
                scores[index] = if (topHalf) .7f + correction.x else .7f
            }
        })
        assertNotNull(ReferencePerspectiveFit.refine(FloatArray(16) { .7f }) { correction, scores ->
            scores.fill(.7f + correction.x)
        })
    }

    @Test fun changingTheManualAlignmentKeepsPerspectiveInReferenceCoordinates() {
        val perspective = ReferencePerspective(.15f, .05f)
        val initial = ReferenceAlignment.of(.1f, 0f, 1f, perspective = perspective)
        val adjusted = initial.transform(0f, 0f, .04f, .08f, 1.2f, rotationChange = 15f)
        assertEquals(perspective, adjusted.perspective)
        assertNull(ReferenceAlignment.Centered.perspective)
    }
}
