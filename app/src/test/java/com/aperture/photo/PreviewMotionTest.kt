package com.aperture.photo

import com.aperture.photo.camera.PreviewMotionTracker
import org.junit.Assert.*
import org.junit.Test

class PreviewMotionTest {
    @Test fun uniformExposureShiftIsNotMotion() {
        val tracker = PreviewMotionTracker()
        assertNull(tracker.update(IntArray(100) { 80 }, 1000))
        assertFalse(tracker.update(IntArray(100) { 120 }, 1200)!!.substantialChange)
    }

    @Test fun spatialChangeIsDetectedWithReusedBuffer() {
        val tracker = PreviewMotionTracker()
        val frame = IntArray(100) { if (it < 50) 50 else 180 }
        tracker.update(frame, 1000)
        for (i in frame.indices) frame[i] = if (i < 50) 180 else 50
        assertTrue(tracker.update(frame, 1200)!!.substantialChange)
        assertFalse(tracker.update(frame, 1400)!!.substantialChange)
    }

    @Test fun invalidFrameAndResetDiscardHistory() {
        val tracker = PreviewMotionTracker()
        tracker.update(IntArray(100), 1000)
        assertNull(tracker.update(intArrayOf(-1), 1200))
        assertNull(tracker.update(IntArray(100), 1400))
        tracker.clear()
        assertNull(tracker.update(IntArray(100), 1600))
    }

    @Test fun nearDuplicateFramesCannotAdvanceMotionEvidence() {
        val tracker = PreviewMotionTracker()
        val a = IntArray(100) { if (it < 50) 40 else 180 }
        val b = IntArray(100) { if (it < 50) 180 else 40 }
        tracker.update(a, 1000)
        assertNull(tracker.update(b, 1050))
        assertEquals(1, tracker.update(b, 1200)!!.consecutiveChanges)
    }

    @Test fun clockRegressionAndLongGapResetMotionEvidence() {
        val tracker = PreviewMotionTracker()
        val a = IntArray(100) { if (it < 50) 40 else 180 }
        val b = IntArray(100) { if (it < 50) 180 else 40 }
        tracker.update(a, 1000)
        assertEquals(1, tracker.update(b, 1200)!!.consecutiveChanges)
        assertNull(tracker.update(a, 1150))
        assertNull(tracker.update(b, 1400))
        assertEquals(1, tracker.update(a, 1600)!!.consecutiveChanges)
        assertNull(tracker.update(b, 2701))
    }
}
