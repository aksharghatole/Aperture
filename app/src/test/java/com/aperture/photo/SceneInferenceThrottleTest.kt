package com.aperture.photo

import com.aperture.photo.camera.SceneInferenceThrottle
import org.junit.Assert.*
import org.junit.Test

class SceneInferenceThrottleTest {
    @Test fun defaultCadenceFitsThreeSampleEvidenceWindow() {
        val throttle = SceneInferenceThrottle()
        assertTrue(throttle.shouldStart(1_000, true, false))
        assertFalse(throttle.shouldStart(1_499, true, false))
        assertTrue(throttle.shouldStart(1_500, true, false))
        assertFalse(throttle.shouldStart(1_999, true, false))
        assertTrue(throttle.shouldStart(2_000, true, false))
    }

    @Test fun enforcesMinimumInterval() {
        val throttle = SceneInferenceThrottle(1_000)
        assertTrue(throttle.shouldStart(1_000, true, false))
        assertFalse(throttle.shouldStart(1_999, true, false))
        assertTrue(throttle.shouldStart(2_000, true, false))
    }

    @Test fun neverStartsWhileAnotherInferenceIsInFlight() {
        val throttle = SceneInferenceThrottle(500)
        assertTrue(throttle.shouldStart(1_000, true, false))
        assertFalse(throttle.shouldStart(2_000, true, true))
        assertTrue(throttle.shouldStart(2_000, true, false))
    }

    @Test fun disablingAndResettingAllowFreshStartAfterReactivation() {
        val throttle = SceneInferenceThrottle(1_000)
        assertTrue(throttle.shouldStart(1_000, true, false))
        assertFalse(throttle.shouldStart(1_500, false, false))
        assertTrue(throttle.shouldStart(1_500, true, false))
        throttle.reset()
        assertTrue(throttle.shouldStart(1_600, true, false))
    }

    @Test fun invalidAndNonMonotonicTimesCannotBypassThrottle() {
        val throttle = SceneInferenceThrottle(300)
        assertFalse(throttle.shouldStart(-1, true, false))
        assertTrue(throttle.shouldStart(1_000, true, false))
        assertFalse(throttle.shouldStart(900, true, false))
        assertFalse(throttle.shouldStart(1_299, true, false))
        assertTrue(throttle.shouldStart(1_300, true, false))
    }

    @Test fun concurrentCallersCannotBothBeAdmittedAtSameTimestamp() {
        val throttle = SceneInferenceThrottle(1)
        assertTrue(throttle.shouldStart(100, true, false))
        assertFalse(throttle.shouldStart(100, true, false))
    }
}
