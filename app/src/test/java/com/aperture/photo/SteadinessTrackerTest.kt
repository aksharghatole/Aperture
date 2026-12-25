package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SteadinessTrackerTest {
    private fun SteadinessTracker.quiet(at: Long) {
        sample(MotionChannel.ROTATION, at, 0f, 0f, 0f)
        sample(MotionChannel.TRANSLATION, at, 0f, 0f, 0f)
    }
    @Test fun requiresBothSensorsAndContinuousEvidence() {
        val tracker = SteadinessTracker()
        assertEquals(Steadiness.UNAVAILABLE, tracker.status(0))
        tracker.start(true)
        tracker.sample(MotionChannel.ROTATION, 100, 0f, 0f, 0f)
        assertEquals(Steadiness.WAITING, tracker.status(100))
        for (t in 200L..1000L step 100) tracker.quiet(t)
        assertFalse(tracker.canCapture(200, 1000, framingStable = true, focusReady = true))
        tracker.quiet(1100)
        assertEquals(Steadiness.STEADY, tracker.status(1100))
        assertTrue(tracker.canCapture(200, 1100, framingStable = true, focusReady = true))
        assertFalse(tracker.canCapture(200, 1100, framingStable = false, focusReady = true))
        assertFalse(tracker.canCapture(200, 1100, framingStable = true, focusReady = false))
        assertFalse(tracker.canCapture(300, 1100, framingStable = true, focusReady = true))
        assertFalse(tracker.canCapture(200, 1400, framingStable = true, focusReady = true))
    }
    @Test fun movementAndGapsResetHold() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (t in 0L..1000L step 100) tracker.quiet(t)
        assertEquals(Steadiness.STEADY, tracker.status(1000))
        tracker.sample(MotionChannel.TRANSLATION, 1050, .5f, 0f, 0f)
        assertEquals(Steadiness.MOVING, tracker.status(1050))
        tracker.quiet(1100)
        tracker.quiet(1500)
        assertEquals(Steadiness.MOVING, tracker.status(1500))
        assertEquals(Steadiness.WAITING, tracker.status(1800))
        tracker.clear()
        assertEquals(Steadiness.UNAVAILABLE, tracker.status(1800))
    }
    @Test fun invalidSamplesAndTimeoutNeverTrigger() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (t in 10000L..11000L step 100) tracker.quiet(t)
        assertFalse(tracker.canCapture(1000, 11000, framingStable = true, focusReady = true))
        tracker.sample(MotionChannel.ROTATION, 11001, Float.NaN, 0f, 0f)
        assertEquals(Steadiness.WAITING, tracker.status(11001))
        assertFalse(tracker.canCapture(10000, 11001, framingStable = true, focusReady = true))
    }

    @Test fun detectsStoppedSensorStreamsAfterTheyHaveStarted() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        assertFalse(tracker.hasStaleSamples(100))
        tracker.sample(MotionChannel.ROTATION, 100, 0f, 0f, 0f)
        assertFalse(tracker.hasStaleSamples(200))
        assertTrue(tracker.hasStaleSamples(351))
    }

    @Test fun reportsMeasuredMovementWithoutConfusingItWithTheInitialSteadinessCheck() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        tracker.quiet(100)
        assertEquals(Steadiness.MOVING, tracker.status(100))
        assertFalse(tracker.hasRecentMovement(100))
        tracker.sample(MotionChannel.ROTATION, 150, .2f, 0f, 0f)
        assertTrue(tracker.hasRecentMovement(150))
        assertFalse(tracker.hasRecentMovement(401))
        for (time in 200L..1000L step 50) tracker.quiet(time)
        assertTrue(tracker.hasRecentMovement(1049))
        assertFalse(tracker.hasRecentMovement(1050))
    }

    @Test fun unreliableAccuracyIsTreatedAsLostEvidenceForArmedCapture() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (time in 0L..1_000L step 100) tracker.quiet(time)
        assertFalse(tracker.hasStaleSamples(1_000))
        tracker.setSensorReliable(MotionChannel.TRANSLATION, false)
        assertTrue(tracker.hasStaleSamples(1_000))
        assertEquals(Steadiness.WAITING, tracker.status(1_000))
    }

    @Test fun unreliableSensorCannotAuthorizeSteadyCaptureUntilAccuracyRecovers() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (time in 0L..1_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.STEADY, tracker.status(1_000))

        tracker.setSensorReliable(MotionChannel.ROTATION, false)
        for (time in 1_100L..2_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.WAITING, tracker.status(2_000))
        assertFalse(tracker.canCapture(1_000, 2_000, framingStable = true, focusReady = true))

        tracker.setSensorReliable(MotionChannel.ROTATION, true)
        for (time in 2_100L..3_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.STEADY, tracker.status(3_000))
        assertTrue(tracker.canCapture(2_100, 3_000, framingStable = true, focusReady = true))
    }

    @Test fun recoveredSteadinessStillExposesMotionDuringCountdown() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (time in 0L..1_000L step 100) tracker.quiet(time)
        assertTrue(tracker.stayedQuietSince(1_000))
        tracker.sample(MotionChannel.ROTATION, 1_050, .5f, 0f, 0f)
        for (time in 1_100L..2_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.STEADY, tracker.status(2_000))
        assertFalse(tracker.stayedQuietSince(1_000))
    }

    @Test fun sensorMagnitudeIsInvariantUnderAxisRotation() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        // Equal vector magnitudes in different device coordinate orientations
        // must produce the same steadiness decision.
        for (time in 0L..1_000L step 100) {
            tracker.sample(MotionChannel.ROTATION, time, .04f, 0f, 0f)
            tracker.sample(MotionChannel.TRANSLATION, time, 0f, .2f, 0f)
        }
        assertEquals(Steadiness.STEADY, tracker.status(1_000))
        tracker.sample(MotionChannel.ROTATION, 1_100, 0f, .04f, 0f)
        tracker.sample(MotionChannel.TRANSLATION, 1_100, 0f, 0f, .2f)
        assertEquals(Steadiness.STEADY, tracker.status(1_100))
    }

    @Test fun exactMotionThresholdsRemainQuietButValuesAboveThemResetHold() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (time in 0L..1_000L step 100) {
            tracker.sample(MotionChannel.ROTATION, time, .065f, 0f, 0f)
            tracker.sample(MotionChannel.TRANSLATION, time, .30f, 0f, 0f)
        }
        assertEquals(Steadiness.STEADY, tracker.status(1_000))
        tracker.sample(MotionChannel.ROTATION, 1_100, .0651f, 0f, 0f)
        tracker.sample(MotionChannel.TRANSLATION, 1_100, .30f, 0f, 0f)
        assertEquals(Steadiness.MOVING, tracker.status(1_100))
    }

    @Test fun timestampRegressionAndFutureQueriesCannotAuthorizeCapture() {
        val tracker = SteadinessTracker()
        tracker.start(true)
        for (time in 0L..1_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.STEADY, tracker.status(1_000))
        tracker.quiet(900)
        assertEquals(Steadiness.WAITING, tracker.status(1_000))
        for (time in 1_100L..2_000L step 100) tracker.quiet(time)
        assertEquals(Steadiness.WAITING, tracker.status(1_999))
        assertFalse(tracker.canCapture(1_100, 1_999, framingStable = true, focusReady = true))
    }
}
