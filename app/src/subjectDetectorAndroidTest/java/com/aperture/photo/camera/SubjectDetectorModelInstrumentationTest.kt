package com.aperture.photo.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubjectDetectorModelInstrumentationTest {
    @Test fun int8DetectorLoadsAndRunsOfflineOnTheDeviceRuntime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detector = MediaPipeSubjectDetectionFactory.create(context)
        val bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.GRAY)
            val detections = detector.detect(bitmap, SystemClock.elapsedRealtime())
            assertNotNull(detections)
            assertTrue(detections.size <= SubjectDetectorModel.MaximumResults)
            assertTrue(detections.all {
                it.confidence.isFinite() && it.confidence in 0f..1f &&
                    it.left.isFinite() && it.top.isFinite() &&
                    it.right.isFinite() && it.bottom.isFinite()
            })
        } finally {
            detector.close()
            bitmap.recycle()
        }
    }
}
