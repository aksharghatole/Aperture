package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class FramingStabilityTrackerTest {
    private val tracker = FramingStabilityTracker(armedAtMillis = 100, mode = ShootingMode.STREET)
    private val aligned = Scene(120, .1f, .05f, FocusRegion(1f / 3f, 1f / 3f))

    private fun sample(scene: Scene = aligned, at: Long, now: Long = at, roll: Float? = 0f) =
        tracker.update(SceneReading(scene, at), roll, now)

    @Test fun requiresThreeFreshAlignedDistinctSamplesAfterArming() {
        assertFalse(sample(at = 0, now = 100))
        assertFalse(sample(at = 200))
        assertFalse(sample(at = 400))
        assertTrue(sample(at = 600))
        assertTrue(tracker.isFreshlyStable(SceneReading(aligned, 600), 700))
        assertFalse(tracker.isFreshlyStable(SceneReading(aligned, 600), 1400))
    }

    @Test fun missingSubjectMovementAndCompositionCuesResetTheGate() {
        assertFalse(sample(at = 100))
        assertFalse(sample(at = 300))
        assertFalse(sample(scene = aligned.copy(focus = null), at = 500))
        assertFalse(sample(at = 700))
        assertFalse(sample(at = 900, roll = 8f))
        assertFalse(sample(at = 1100))
        assertFalse(sample(at = 1300))
        assertFalse(sample(at = 1500, roll = Float.NaN))
        assertFalse(sample(at = 1700))
        assertFalse(sample(at = 1900))
        assertTrue(sample(at = 2100))
    }

    @Test fun staleConflictingAndRepeatedSamplesCannotArmCapture() {
        assertFalse(sample(at = 100))
        assertFalse(sample(at = 300))
        assertFalse(sample(at = 500, now = 1300))
        assertFalse(sample(at = 700))
        assertFalse(sample(at = 700))
        assertFalse(sample(scene = aligned.copy(focus = FocusRegion(.9f, .9f)), at = 900))
    }
}
