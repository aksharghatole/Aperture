package com.aperture.photo

import com.aperture.photo.camera.LumaFrame
import com.aperture.photo.camera.ReferenceChromaPlane
import com.aperture.photo.camera.ReferenceColorRange
import com.aperture.photo.camera.ReferenceFrameSampler
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReferenceFrameSamplerTest {
    @Test fun chromaUsesTheSameCropRotationAndMirrorAsLuma() = runBlocking {
        val sampler = ReferenceFrameSampler()
        val frame = LumaFrame(ByteBuffer.wrap(ByteArray(24) { it.toByte() }), 6, 4, 6, 1,
            2, 0, 6, 4, 90)
        val cbValues = intArrayOf(0, 0, 99, 0, 111, 0, 123, 0, 99, 0, 135, 0, 147)
        val cbBytes = ByteBuffer.wrap(ByteArray(cbValues.size) { cbValues[it].toByte() })
        cbBytes.position(2)
        val cb = ReferenceChromaPlane(cbBytes, 6, 4, 6, 2)
        val cr = ReferenceChromaPlane(ByteBuffer.wrap(ByteArray(6) { 128.toByte() }), 6, 4, 3, 1)
        val active = async(start = CoroutineStart.UNDISPATCHED) { sampler.nextFrame() }
        sampler.offer(frame, mirrored = true) { cb to cr }
        val copy = checkNotNull(active.await())
        assertEquals(9f, copy.sample(.375f, .375f), 0f)
        assertEquals(ReferenceColorRange.preview(111, 128), copy.colorAt(.375f, .375f))
        assertEquals(ReferenceColorRange.preview(147, 128), copy.colorAt(.875f, .875f))

        val truncated = ReferenceChromaPlane(ByteBuffer.allocate(5), 6, 4, 3, 1)
        val fallback = async(start = CoroutineStart.UNDISPATCHED) { sampler.nextFrame() }
        sampler.offer(frame, mirrored = true) { cb to truncated }
        val lumaOnly = checkNotNull(fallback.await())
        assertEquals(9f, lumaOnly.sample(.375f, .375f), 0f)
        assertNull(lumaOnly.colorAt(.375f, .375f))
    }

    @Test fun cancellationDropsPendingFrameAndDoesNotAffectNextRequest() = runBlocking {
        val sampler = ReferenceFrameSampler()
        val frame = LumaFrame(ByteBuffer.wrap(byteArrayOf(30, 40, 60, 70)), 2, 2, 2, 1,
            0, 0, 2, 2, 0)
        val paused = async(start = CoroutineStart.UNDISPATCHED) { sampler.nextFrame() }
        sampler.cancel()
        sampler.offer(frame, mirrored = false)
        assertNull(paused.await())

        val abandoned = async(start = CoroutineStart.UNDISPATCHED) { sampler.nextFrame() }
        abandoned.cancelAndJoin()
        val active = async(start = CoroutineStart.UNDISPATCHED) { sampler.nextFrame() }
        sampler.offer(frame, mirrored = true)
        val copy = checkNotNull(active.await())
        assertEquals(40f, copy.sample(.25f, .25f), 0f)
        assertEquals(30f, copy.sample(.75f, .25f), 0f)
    }
}
