package com.aperture.photo

import com.aperture.photo.camera.HdrCaptureGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrCaptureGuardTest {
    @Test fun captureRequiresAnActivePreviewAndResumedScreen() {
        val guard = HdrCaptureGuard()
        assertNull(guard.start(previewReady = false, resumed = true))
        assertNull(guard.start(previewReady = true, resumed = false))
        assertTrue(guard.accepts(checkNotNull(guard.start(previewReady = true, resumed = true))))
    }

    @Test fun pauseOrRebindInvalidatesLateSaveEvenAfterPreviewResumes() {
        val guard = HdrCaptureGuard()
        val before = checkNotNull(guard.start(previewReady = true, resumed = true))
        guard.invalidate()
        val after = checkNotNull(guard.start(previewReady = true, resumed = true))
        assertFalse(guard.accepts(before))
        assertTrue(guard.accepts(after))
    }
}
