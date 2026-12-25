package com.aperture.photo

import com.aperture.photo.camera.samplePlane
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test

class Places365ImagePreprocessorTest {
    @Test fun clampsBilinearSamplingAtTheLastPixel() {
        val plane = ByteBuffer.wrap(byteArrayOf(10, 20, 30, 40))
        assertEquals(40f, samplePlane(plane, 0, 1f, 1f, 2, 1, 2, 2), 0f)
        assertEquals(40f, samplePlane(plane, 0, 1.5f, 1.5f, 2, 1, 2, 2), 0f)
    }

    @Test fun bilinearlyInterpolatesInteriorSamples() {
        val plane = ByteBuffer.wrap(byteArrayOf(10, 20, 30, 40))
        assertEquals(25f, samplePlane(plane, 0, .5f, .5f, 2, 1, 2, 2), 0f)
    }

    @Test fun respectsPlaneBaseAndPixelStride() {
        val plane = ByteBuffer.wrap(byteArrayOf(99, 10, 99, 20, 99, 30, 99, 40))
        assertEquals(40f, samplePlane(plane, 1, 1f, 1f, 4, 2, 2, 2), 0f)
    }
}
