package com.aperture.photo

import com.aperture.photo.imaging.PhotoQuality
import org.junit.Assert.*
import org.junit.Test

class PhotoQualityTest {
    private fun gray(v: Int) = 0xff000000.toInt() or (v * 0x010101)
    @Test fun opaqueFlatDarkPhotoReportsLowLocalContrastWithoutCallingItFocusFailure() {
        val review = PhotoQuality.review(IntArray(64 * 64) { gray(0) }, 64, 64)!!
        assertEquals(100, review.nearBlackPercent)
        assertEquals(0, review.nearWhitePercent)
        assertEquals(0, review.tonalSpan)
        assertEquals(0, review.detailPercent)
        assertTrue(review.findings.any { it.contains("shadows") })
        val localContrastFinding = review.findings.single { it.contains("local luminance transitions") }
        assertTrue(localContrastFinding.contains("Smooth subjects"))
        assertTrue(localContrastFinding.contains("full resolution"))
        assertFalse(localContrastFinding.contains("focus failure"))
    }
    @Test fun distinctTonesAndTransitionsAreMeasured() {
        val review = PhotoQuality.review(IntArray(64 * 64) { if (it % 2 == 0) gray(0) else gray(255) }, 64, 64)!!
        assertEquals(50, review.nearBlackPercent)
        assertEquals(50, review.nearWhitePercent)
        assertEquals(255, review.tonalSpan)
        assertEquals(50, review.detailPercent)
    }
    @Test fun saturatedChannelIsNotMisreportedAsWhite() {
        val review = PhotoQuality.review(IntArray(64 * 64) { 0xffff0000.toInt() }, 64, 64)!!
        assertEquals(100, review.channelClippingPercent)
        assertEquals(0, review.nearWhitePercent)
        assertTrue(review.findings.any { it.contains("RGB") })
    }
    @Test fun transparencyAndInsufficientDataAreHandled() {
        assertNull(PhotoQuality.review(IntArray(64 * 64) { 0x80ffffff.toInt() }, 64, 64))
        assertNull(PhotoQuality.review(IntArray(7 * 7) { gray(128) }, 7, 7))
        val small = PhotoQuality.review(IntArray(8 * 8) { gray(128) }, 8, 8)!!
        assertNull(small.detailPercent)
        assertEquals(64, small.sampleCount)
    }
}
