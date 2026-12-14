package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class LightDistributionTest {
    @Test fun uniformPreviewHasNoDirection() {
        assertNull(LightDistribution.measure(IntArray(25) { 120 }, 5, 5)?.dominantBrightRegion)
    }

    @Test fun mirroredPreviewReversesHorizontalEvidence() {
        val samples = IntArray(25) { if (it % 5 < 2) 200 else 50 }
        val mirrored = IntArray(25) { samples[it / 5 * 5 + 4 - it % 5] }
        assertEquals(BrightRegion.LEFT, Composition.measure(samples, 5, 5).lightDistribution?.dominantBrightRegion)
        assertEquals(BrightRegion.RIGHT, Composition.measure(mirrored, 5, 5).lightDistribution?.dominantBrightRegion)
    }

    @Test fun verticalAndAmbiguousEvidence() {
        assertEquals(BrightRegion.TOP, LightDistribution.measure(IntArray(16) { if (it < 8) 200 else 50 }, 4, 4)?.dominantBrightRegion)
        assertNull(LightDistribution(80f, 75f).dominantBrightRegion)
        assertNull(LightDistribution(20f, 0f).dominantBrightRegion)
        assertNull(LightDistribution.measure(IntArray(9) { -1 }, 3, 3))
    }
}
