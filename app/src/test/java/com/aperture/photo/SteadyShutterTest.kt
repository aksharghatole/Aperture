package com.aperture.photo

import com.aperture.photo.camera.SteadyShutter
import com.aperture.photo.camera.SteadyShutterStep
import org.junit.Assert.assertEquals
import org.junit.Test

class SteadyShutterTest {
    @Test fun countsDownOnlyWithEvidenceAndFiresOnce() {
        val shutter = SteadyShutter(100L)
        assertEquals(SteadyShutterStep.WAITING, shutter.update(900L, ready = false))
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_000L, ready = true))
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_500L, ready = true))
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_999L, ready = true))
        assertEquals(SteadyShutterStep.CAPTURE, shutter.update(2_000L, ready = true))
        assertEquals(SteadyShutterStep.FINISHED, shutter.update(2_001L, ready = true))
    }

    @Test fun losingEvidenceAtTheDeadlineCancelsEvenIfItReturns() {
        val shutter = SteadyShutter(100L)
        shutter.update(1_000L, ready = true)
        assertEquals(SteadyShutterStep.LOST_EVIDENCE, shutter.update(2_000L, ready = false))
        assertEquals(SteadyShutterStep.FINISHED, shutter.update(2_100L, ready = true))
    }

    @Test fun missingCountdownPollsCannotTriggerCapture() {
        val shutter = SteadyShutter(100L)
        shutter.update(1_000L, ready = true)
        assertEquals(SteadyShutterStep.LOST_EVIDENCE, shutter.update(2_000L, ready = true))
        assertEquals(SteadyShutterStep.FINISHED, shutter.update(2_100L, ready = true))
    }

    @Test fun backwardsCountdownClockCancelsCapture() {
        val shutter = SteadyShutter(100L)
        shutter.update(1_000L, ready = true)
        assertEquals(SteadyShutterStep.LOST_EVIDENCE, shutter.update(999L, ready = true))
    }

    @Test fun timeoutWinsOverTheCountdown() {
        val shutter = SteadyShutter(100L)
        shutter.update(9_100L, ready = true)
        assertEquals(SteadyShutterStep.TIMED_OUT, shutter.update(10_100L, ready = true))
        assertEquals(SteadyShutterStep.FINISHED, shutter.update(10_101L, ready = true))
    }
}


    @Test fun evidenceGapAtTheLimitRemainsValid() {
        val shutter = SteadyShutter(100L)
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_000L, ready = true))
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_500L, ready = true))
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(2_000L, ready = true))
        assertEquals(SteadyShutterStep.CAPTURE, shutter.update(2_500L, ready = true))
    }

    @Test fun evidenceGapBeyondTheLimitCancelsTheOneShot() {
        val shutter = SteadyShutter(100L)
        assertEquals(SteadyShutterStep.COUNTDOWN, shutter.update(1_000L, ready = true))
        assertEquals(SteadyShutterStep.LOST_EVIDENCE, shutter.update(1_501L, ready = true))
        assertEquals(SteadyShutterStep.FINISHED, shutter.update(1_600L, ready = true))
    }
