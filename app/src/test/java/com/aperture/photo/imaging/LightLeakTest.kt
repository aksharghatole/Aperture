package com.aperture.photo.imaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightLeakTest {
    private val pixel = 0x80404040.toInt()
    @Test fun neutralAndOutsideSpreadAreUnchanged() {
        assertEquals(pixel, LightLeak().apply(pixel, 0f, .5f))
        assertEquals(pixel, LightLeak(1f).apply(pixel, .8f, .5f))
    }
    @Test fun warmEdgePreservesAlphaAndFades() {
        val leak = LightLeak(1f)
        val near = leak.apply(pixel, 0f, .5f)
        val middle = leak.apply(pixel, .2f, .5f)
        assertEquals(128, near ushr 24)
        assertTrue((near ushr 16 and 255) > (near ushr 8 and 255))
        assertTrue((near ushr 16 and 255) > (middle ushr 16 and 255))
        assertEquals(near, LightLeak(1f, LeakEdge.RIGHT).apply(pixel, 1f, .5f))
    }
}
