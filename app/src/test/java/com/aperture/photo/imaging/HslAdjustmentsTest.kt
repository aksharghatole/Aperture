package com.aperture.photo.imaging

import org.junit.Assert.assertEquals
import org.junit.Test

class HslAdjustmentsTest {
    @Test fun neutralAndUnselectedPixelsAreUnchanged() {
        val grade = HslAdjustments(mapOf(HueBand.RED to HslAdjustment(saturation = -1f)))
        assertEquals(0xff808080.toInt(), grade.apply(0xff808080.toInt()))
        assertEquals(0xff0000ff.toInt(), grade.apply(0xff0000ff.toInt()))
        assertEquals(0x80808080.toInt(), grade.apply(0x80ff0000.toInt()))
    }

    @Test fun redHueShiftAndLuminanceEndpoints() {
        val shift = HslAdjustments(mapOf(HueBand.RED to HslAdjustment(hue = 1f)))
        assertEquals(0xffff8000.toInt(), shift.apply(0xffff0000.toInt()))
        val dark = HslAdjustments(mapOf(HueBand.RED to HslAdjustment(luminance = -1f)))
        assertEquals(0xff000000.toInt(), dark.apply(0xffff0000.toInt()))
    }

    @Test fun emptyGradeIsExactIdentity() {
        val grade = HslAdjustments(emptyMap())
        assertEquals(0x12345678, grade.apply(0x12345678))
    }
}
