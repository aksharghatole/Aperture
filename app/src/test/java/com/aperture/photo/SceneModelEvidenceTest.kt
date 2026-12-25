package com.aperture.photo

import com.aperture.photo.camera.SceneModelEvidencePolicy
import com.aperture.photo.camera.SceneModelEvidenceTracker
import com.aperture.photo.camera.SceneModelPrediction
import org.junit.Assert.*
import org.junit.Test

class SceneModelEvidenceTest {
    private fun prediction(label: String = "landscape", confidence: Float = .82f,
        runnerUp: Float = .31f, at: Long) =
        SceneModelPrediction(label, confidence, runnerUp, at)

    @Test fun rejectsLowConfidenceAndAmbiguousPredictions() {
        assertNull(SceneModelEvidencePolicy.accept(prediction(confidence = .59f, at = 1000), 1000))
        assertNull(SceneModelEvidencePolicy.accept(prediction(confidence = .75f, runnerUp = .61f, at = 1000), 1000))
        assertNull(SceneModelEvidencePolicy.accept(prediction(confidence = Float.NaN, at = 1000), 1000))
        assertNull(SceneModelEvidencePolicy.accept(prediction(runnerUp = Float.POSITIVE_INFINITY, at = 1000), 1000))
        assertNull(SceneModelEvidencePolicy.accept(prediction(label = " ", at = 1000), 1000))
    }

    @Test fun rejectsLabelsOutsideTheSupportedCameraTaxonomy() {
        for (label in listOf("indoor", "outdoor", "unknown", "Landscape", "landscape ")) {
            assertNull(SceneModelEvidencePolicy.accept(prediction(label = label, at = 1000), 1000))
        }
        assertNotNull(SceneModelEvidencePolicy.accept(prediction(label = "architecture", at = 1000), 1000))
        assertNotNull(SceneModelEvidencePolicy.accept(prediction(label = "documents", at = 1000), 1000))
    }

    @Test fun rejectsStaleAndFuturePredictions() {
        assertNull(SceneModelEvidencePolicy.accept(prediction(at = 1000), 1800))
        assertNull(SceneModelEvidencePolicy.accept(prediction(at = 1001), 1000))
        assertNotNull(SceneModelEvidencePolicy.accept(prediction(at = 1000), 1799))
    }

    @Test fun requiresThreeDistinctAgreeingFreshFrames() {
        val tracker = SceneModelEvidenceTracker()
        assertNull(tracker.update(prediction(at = 1000), 1000))
        assertNull(tracker.update(prediction(at = 1000), 1100))
        assertNull(tracker.update(prediction(at = 1300), 1300))
        assertNull(tracker.update(prediction(at = 1600), 1600))
        assertEquals("landscape", tracker.update(prediction(at = 1900), 1900))
    }

    @Test fun ambiguityConflictAndLongGapsResetEvidence() {
        val tracker = SceneModelEvidenceTracker()
        assertNull(tracker.update(prediction(at = 1000), 1000))
        assertNull(tracker.update(prediction(confidence = .7f, runnerUp = .6f, at = 1300), 1300))
        assertNull(tracker.update(prediction(at = 1600), 1600))
        assertNull(tracker.update(prediction("food", at = 1900), 1900))
        assertNull(tracker.update(prediction("food", at = 2700), 2700))
        assertNull(tracker.update(prediction("food", at = 3000), 3000))
        assertEquals("food", tracker.update(prediction("food", at = 3300), 3300))
    }

    @Test fun outOfOrderFramesCannotCompleteEvidence() {
        val tracker = SceneModelEvidenceTracker()
        assertNull(tracker.update(prediction(at = 1000), 1000))
        assertNull(tracker.update(prediction(at = 1350), 1350))
        assertNull(tracker.update(prediction(at = 1200), 1400))
        assertNull(tracker.update(prediction(at = 1550), 1550))
        assertNull(tracker.update(prediction(at = 1900), 1900))
        assertEquals("landscape", tracker.update(prediction(at = 2250), 2250))
    }
}
