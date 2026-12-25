package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SubjectLightTest {
    @Test fun darkCenterAgainstBrightSurroundings() {
        val samples = IntArray(400) { if (it % 20 in 7..12 && it / 20 in 7..12) 45 else 180 }
        assertTrue(SubjectLight.measure(samples, 20, 20, FocusRegion(.5f, .5f))!!.possibleBacklight)
    }
    @Test fun uniformAndBlackFramesAreNotBacklightEvidence() {
        for (value in listOf(0, 50, 180)) {
            assertFalse(SubjectLight.measure(IntArray(400) { value }, 20, 20, FocusRegion(.5f, .5f))!!.possibleBacklight)
        }
    }
    @Test fun groupRegionCanBeMeasuredAgainstItsSurroundings() {
        val samples = IntArray(40 * 20) { index ->
            val x = index % 40
            val y = index / 40
            if (x in 12..27 && y in 5..15) 45 else 190
        }
        val group = PortraitGroup(.3f, .2f, .7f, .8f, FocusRegion(.5f, .5f))
        val light = SubjectLight.measure(samples, 40, 20, group)
        assertNotNull(light)
        assertTrue(light!!.possibleBacklight)
    }

    @Test fun rejectsInvalidGroupBounds() {
        val samples = IntArray(400) { 100 }
        val invalid = PortraitGroup(.8f, .2f, .2f, .8f, FocusRegion(.5f, .5f))
        assertNull(SubjectLight.measure(samples, 20, 20, invalid))
    }

    @Test fun rejectsInvalidOrClippedAnchors() {
        val samples = IntArray(400) { 100 }
        assertNull(SubjectLight.measure(samples, 20, 20, FocusRegion(Float.NaN, .5f)))
        assertNull(SubjectLight.measure(samples, 20, 20, FocusRegion(.02f, .5f)))
    }
}
