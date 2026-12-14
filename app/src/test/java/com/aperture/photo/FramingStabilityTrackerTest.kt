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

    @Test fun newTiltInvalidatesEvenWhenThePreviewSampleHasNotChanged() {
        assertFalse(sample(at = 200))
        assertFalse(sample(at = 400))
        assertTrue(sample(at = 600))
        assertFalse(sample(at = 600, now = 675, roll = 12f))
        assertFalse(sample(at = 600, now = 700))
    }

    @Test fun previewMovementResetsGateEvenWithStableSubjectPosition() {
        assertFalse(sample(at = 200))
        assertFalse(sample(at = 400))
        assertTrue(sample(at = 600))
        val moving = aligned.copy(previewMotion = PreviewMotion(30f, .5f))
        assertFalse(tracker.isFreshlyStable(SceneReading(moving, 600), 650))
        assertFalse(sample(scene = moving, at = 800))
        assertFalse(sample(at = 1000))
        assertFalse(sample(at = 1200))
        assertTrue(sample(at = 1400))
    }

    @Test fun userSelectedAnchorControlsWhetherFramingIsReady() {
        val centered = FramingStabilityTracker(100L, ShootingMode.STREET, CompositionAnchor.CENTER)
        for (time in 200L..600L step 200) {
            assertFalse(centered.update(SceneReading(aligned, time), 0f, time))
        }
        val center = aligned.copy(focus = FocusRegion(.5f, .5f))
        assertFalse(centered.update(SceneReading(center, 800L), 0f, 800L))
        assertFalse(centered.update(SceneReading(center, 1_000L), 0f, 1_000L))
        assertTrue(centered.update(SceneReading(center, 1_200L), 0f, 1_200L))
    }
}
