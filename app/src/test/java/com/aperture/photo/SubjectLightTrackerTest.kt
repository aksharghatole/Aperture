package com.aperture.photo

import com.aperture.photo.camera.SubjectLight
import com.aperture.photo.camera.SubjectLightTracker
import org.junit.Assert.*
import org.junit.Test

class SubjectLightTrackerTest {
    private val dark = SubjectLight(45f, 180f)
    private val balanced = SubjectLight(120f, 130f)

    @Test fun requiresThreeConsecutiveReadings() {
        val tracker = SubjectLightTracker()
        assertNull(tracker.update(dark))
        assertNull(tracker.update(dark))
        assertEquals(dark, tracker.update(dark))
        assertEquals(dark, tracker.update(dark))
    }

    @Test fun missingOrBalancedEvidenceClearsHistory() {
        val tracker = SubjectLightTracker()
        repeat(3) { tracker.update(dark) }
        assertEquals(balanced, tracker.update(balanced))
        assertNull(tracker.update(dark))
        assertNull(tracker.update(null))
        assertNull(tracker.update(dark))
        assertNull(tracker.update(dark))
        assertEquals(dark, tracker.update(dark))
    }
}
