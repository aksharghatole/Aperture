package com.aperture.photo.imaging
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAdjustmentTest {
    private val mask = LocalMask.Linear(0f, .5f, 1f, .5f)
    @Test fun exposurePreservesAlphaAndOutsidePixels() {
        val a = LocalAdjustment(mask, exposure = 1f)
        val pixel = 0x80404040.toInt()
        assertEquals(0x80808080.toInt(), a.apply(pixel, 0f, .5f))
        assertEquals(0x80606060.toInt(), a.apply(pixel, .5f, .5f))
        assertEquals(pixel, a.apply(pixel, 1f, .5f))
    }
    @Test fun desaturationAndNeutral() {
        val pixel = 0xffff0000.toInt()
        assertEquals(0xff363636.toInt(), LocalAdjustment(mask, saturation = -1f).apply(pixel, 0f, .5f))
        assertEquals(pixel, LocalAdjustment(mask).apply(pixel, 0f, .5f))
    }
}
