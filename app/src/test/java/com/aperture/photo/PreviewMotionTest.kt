package com.aperture.photo

import com.aperture.photo.camera.PreviewMotionTracker
import org.junit.Assert.*
import org.junit.Test

class PreviewMotionTest {
    @Test fun uniformExposureShiftIsNotMotion() {
        val tracker = PreviewMotionTracker()
        assertNull(tracker.update(IntArray(100) { 80 }))
        assertFalse(tracker.update(IntArray(100) { 120 })!!.substantialChange)
    }

    @Test fun spatialChangeIsDetectedWithReusedBuffer() {
        val tracker = PreviewMotionTracker()
        val frame = IntArray(100) { if (it < 50) 50 else 180 }
        tracker.update(frame)
        for (i in frame.indices) frame[i] = if (i < 50) 180 else 50
        assertTrue(tracker.update(frame)!!.substantialChange)
        assertFalse(tracker.update(frame)!!.substantialChange)
    }

    @Test fun invalidFrameAndResetDiscardHistory() {
        val tracker = PreviewMotionTracker()
        tracker.update(IntArray(100))
        assertNull(tracker.update(intArrayOf(-1)))
        assertNull(tracker.update(IntArray(100)))
        tracker.clear()
        assertNull(tracker.update(IntArray(100)))
    }
}
