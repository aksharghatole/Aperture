package com.aperture.photo.camera

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Copies one frame on demand, before CameraX closes its image buffer. */
internal class ReferenceFrameSampler {
    private val pending = AtomicReference<CompletableDeferred<ReferenceRaster?>?>()

    suspend fun nextFrame(): ReferenceRaster? {
        val request = CompletableDeferred<ReferenceRaster?>()
        pending.getAndSet(request)?.complete(null)
        return try {
            withTimeoutOrNull(1_200L) { request.await() }
        } finally {
            pending.compareAndSet(request, null)
        }
    }

    fun offer(
        frame: LumaFrame, mirrored: Boolean,
        colorPlanes: () -> Pair<ReferenceChromaPlane, ReferenceChromaPlane>? = { null }
    ) {
        val request = pending.get() ?: return
        val factor = ReferenceRaster.MaxEdge.toFloat() / maxOf(frame.width, frame.height)
        val width = (frame.width * factor).roundToInt().coerceIn(1, ReferenceRaster.MaxEdge)
        val height = (frame.height * factor).roundToInt().coerceIn(1, ReferenceRaster.MaxEdge)
        val planes = colorPlanes()?.takeIf { (cb, cr) -> cb.valid && cr.valid }
        val color = planes?.let { IntArray(width * height) }
        val pixels = IntArray(width * height) { i ->
            if (planes != null && color != null) {
                val (cb, cr) = planes
                color[i] = frame.sampleAt(i % width, i / width, width, height, mirrored) { column, row ->
                    ReferenceColorRange.preview(cb.sample(column, row), cr.sample(column, row))
                }
            }
            frame.sample(i % width, i / width, width, height, mirrored)
        }
        if (pending.compareAndSet(request, null)) {
            request.complete(ReferenceRaster(width, height, pixels, frame.width.toFloat() / frame.height, color))
        }
    }

    fun cancel() {
        pending.getAndSet(null)?.complete(null)
    }
}
