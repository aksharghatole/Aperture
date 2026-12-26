package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SubjectMotionTrackerTest {
    private val scene = Scene(130, .12f, .08f, null)

    private fun person(centerX: Float, confidence: Float = .90f) = SubjectDetection(
        category = "person",
        confidence = confidence,
        bounds = SubjectBoundingBox(centerX - .10f, .30f, centerX + .10f, .70f)
    )

    private fun reading(at: Long, detection: SubjectDetection = person(.20f), detectionAt: Long = at) =
        SceneReading(
            scene = scene,
            sampledAtMillis = at,
            subjectDetection = SubjectDetectionReading(listOf(detection), detectionAt)
        )

    @Test fun requiresRepeatedFreshMovementWhilePhoneIsSteady() {
        val tracker = SubjectMotionTracker()
        assertNull(tracker.update(reading(1_000L), Steadiness.STEADY, 1_000L))
        assertNull(tracker.update(reading(1_500L, person(.27f)), Steadiness.STEADY, 1_500L))
        val moving = tracker.update(reading(2_000L, person(.34f)), Steadiness.STEADY, 2_000L)
        assertNotNull(moving)
        assertEquals("person", moving?.category)
        assertEquals(2, moving?.agreeingIntervals)
        assertTrue(moving!!.displacement >= .025f)
        assertTrue(moving.confidence >= SubjectDetectionPolicy.MinimumConfidence)
    }

    @Test fun staticSubjectDoesNotProduceMotionEvidence() {
        val tracker = SubjectMotionTracker()
        for (at in listOf(1_000L, 1_500L, 2_000L, 2_500L)) {
            assertNull(tracker.update(reading(at), Steadiness.STEADY, at))
        }
    }

    @Test fun phoneMovementInvalidatesSubjectMotionInference() {
        val tracker = SubjectMotionTracker()
        assertNull(tracker.update(reading(1_000L), Steadiness.STEADY, 1_000L))
        assertNull(tracker.update(reading(1_500L, person(.30f)), Steadiness.MOVING, 1_500L))
        assertNull(tracker.update(reading(2_000L, person(.40f)), Steadiness.STEADY, 2_000L))
        assertNull(tracker.update(reading(2_500L, person(.48f)), Steadiness.STEADY, 2_500L))
    }

    @Test fun duplicateAndTooCloseDetectionsCannotAdvanceTheTrack() {
        val tracker = SubjectMotionTracker()
        val first = reading(1_000L)
        assertNull(tracker.update(first, Steadiness.STEADY, 1_000L))
        assertNull(tracker.update(reading(1_500L, person(.28f)), Steadiness.STEADY, 1_500L))
        assertNull(tracker.update(reading(1_500L, person(.40f)), Steadiness.STEADY, 1_700L))
        assertNull(tracker.update(reading(1_600L, person(.40f)), Steadiness.STEADY, 1_700L))
        assertNotNull(tracker.update(reading(2_000L, person(.35f)), Steadiness.STEADY, 2_000L))
    }

    @Test fun staleLowConfidenceAndLostDetectionsAreUnavailable() {
        val staleTracker = SubjectMotionTracker()
        assertNull(staleTracker.update(
            reading(2_000L, person(.20f), detectionAt = 500L), Steadiness.STEADY, 2_000L
        ))

        val weakTracker = SubjectMotionTracker()
        assertNull(weakTracker.update(
            reading(1_000L, person(.20f, confidence = .4f)), Steadiness.STEADY, 1_000L
        ))

        val lostTracker = SubjectMotionTracker()
        assertNull(lostTracker.update(reading(1_000L), Steadiness.STEADY, 1_000L))
        assertNull(lostTracker.update(
            SceneReading(scene, 1_500L, subjectDetection = SubjectDetectionReading(emptyList(), 1_500L)),
            Steadiness.STEADY,
            1_500L
        ))
        assertNull(lostTracker.update(reading(2_000L, person(.45f)), Steadiness.STEADY, 2_000L))
    }

    @Test fun alternatingBoxJitterCannotCountAsSustainedSubjectMovement() {
        val tracker = SubjectMotionTracker()
        assertNull(tracker.update(reading(1_000L, person(.20f)), Steadiness.STEADY, 1_000L))
        assertNull(tracker.update(reading(1_500L, person(.28f)), Steadiness.STEADY, 1_500L))
        assertNull(tracker.update(reading(2_000L, person(.20f)), Steadiness.STEADY, 2_000L))
        assertNull(tracker.update(reading(2_500L, person(.28f)), Steadiness.STEADY, 2_500L))
        assertNull(tracker.update(reading(3_000L, person(.20f)), Steadiness.STEADY, 3_000L))
    }

    @Test fun broadFrameWideChangeInvalidatesSubjectMotionEvenWhenImuIsSteady() {
        val tracker = SubjectMotionTracker()
        assertNull(tracker.update(reading(1_000L, person(.20f)), Steadiness.STEADY, 1_000L))
        val broadChange = scene.copy(previewMotion = PreviewMotion(22f, .62f, 3))
        assertNull(tracker.update(
            SceneReading(broadChange, 1_500L,
                subjectDetection = SubjectDetectionReading(listOf(person(.30f)), 1_500L)),
            Steadiness.STEADY,
            1_500L
        ))
        assertNull(tracker.update(reading(2_000L, person(.40f)), Steadiness.STEADY, 2_000L))
        assertNull(tracker.update(reading(2_500L, person(.50f)), Steadiness.STEADY, 2_500L))
    }

    @Test fun staticCocoCategoriesDoNotClaimSubjectMotion() {
        val tracker = SubjectMotionTracker()
        fun chair(at: Long, center: Float) = SceneReading(
            scene, at,
            subjectDetection = SubjectDetectionReading(
                listOf(SubjectDetection("chair", .99f,
                    SubjectBoundingBox(center - .1f, .3f, center + .1f, .7f))),
                at
            )
        )
        assertNull(tracker.update(chair(1_000L, .20f), Steadiness.STEADY, 1_000L))
        assertNull(tracker.update(chair(1_500L, .30f), Steadiness.STEADY, 1_500L))
        assertNull(tracker.update(chair(2_000L, .40f), Steadiness.STEADY, 2_000L))
    }
}
