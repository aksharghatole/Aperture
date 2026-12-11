package com.aperture.photo.imaging

import org.junit.Assert.*
import org.junit.Test

class LocalMaskTest {
    @Test fun radialFeatherAndInversion() {
        val mask = LocalMask.Radial(.5f, .5f, .4f, .2f)
        assertEquals(1f, mask.weight(.5f, .5f), .001f)
        assertEquals(.5f, mask.weight(.8f, .5f), .001f)
        assertEquals(0f, mask.weight(1f, .5f), .001f)
        assertEquals(1f, mask.copy(inverted = true).weight(1f, .5f), .001f)
    }

    @Test fun linearGradientProjectsAlongAxis() {
        val mask = LocalMask.Linear(.2f, .5f, .8f, .5f)
        assertEquals(1f, mask.weight(0f, 0f), .001f)
        assertEquals(.5f, mask.weight(.5f, 1f), .001f)
        assertEquals(0f, mask.weight(1f, 1f), .001f)
        assertEquals(0f, mask.copy(inverted = true).weight(0f, 0f), .001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDegenerateGradient() {
        LocalMask.Linear(.5f, .5f, .5f, .5f)
    }
}
