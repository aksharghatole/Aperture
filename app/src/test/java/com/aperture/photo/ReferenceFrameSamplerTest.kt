package com.aperture.photo

import com.aperture.photo.camera.LumaFrame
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
