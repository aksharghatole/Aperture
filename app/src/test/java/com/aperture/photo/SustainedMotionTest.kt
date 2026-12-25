package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SustainedMotionTest {
    @Test fun motionStreakResetsOnStableFrame() {
        val tracker = PreviewMotionTracker()
        val a = IntArray(100) { if (it < 50) 40 else 180 }
        val b = IntArray(100) { if (it < 50) 180 else 40 }
        tracker.update(a, 1000)
        assertEquals(1, tracker.update(b, 1200)!!.consecutiveChanges)
        assertEquals(2, tracker.update(a, 1400)!!.consecutiveChanges)
        assertEquals(3, tracker.update(b, 1600)!!.consecutiveChanges)
        assertEquals(0, tracker.update(b, 1800)!!.consecutiveChanges)
        tracker.clear()
        assertNull(tracker.update(a, 2000))
    }

    @Test fun onlySustainedDimMotionTriggersAdvice() {
        val scene = Scene(40, .6f, 0f, null, previewMotion = PreviewMotion(30f, .5f, 3))
        fun advice(s: Scene) = Composition.guidance(s, null, ShootingMode.STREET)
        assertTrue(advice(scene).contains("Preview changing in low light"))
        assertFalse(advice(scene.copy(brightness = 120)).contains("Preview changing in low light"))
        assertFalse(advice(scene.copy(previewMotion = PreviewMotion(30f, .5f, 1))).contains("Preview changing in low light"))
        assertFalse(Composition.guidance(scene, null, ShootingMode.STREET, manualSubject = true).contains("Preview changing in low light"))
    }

    @Test fun uniformExposureShiftDoesNotCountAsSpatialMotion() {
        val tracker = PreviewMotionTracker()
        val before = IntArray(100) { if (it < 50) 40 else 180 }
        val brighter = IntArray(100) { if (it < 50) 55 else 195 }
        tracker.update(before, 1_000L)

        val motion = tracker.update(brighter, 1_200L)!!

        assertFalse(motion.substantialChange)
        assertEquals(0, motion.consecutiveChanges)
        assertEquals(0f, motion.meanResidual, .001f)
    }

    @Test fun tooSoonSamplesDoNotAdvanceTheMotionStreak() {
        val tracker = PreviewMotionTracker()
        val before = IntArray(100) { if (it < 50) 40 else 180 }
        val moved = IntArray(100) { if (it < 50) 180 else 40 }
        tracker.update(before, 1_000L)

        assertNull(tracker.update(moved, 1_050L))
        assertEquals(1, tracker.update(moved, 1_200L)!!.consecutiveChanges)
    }
}
