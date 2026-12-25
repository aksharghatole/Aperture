package com.aperture.photo.camera

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns a single background inference lane. Input frames are copied before the camera image is
 * closed; stale results are discarded after reset. The caller must reset on pause/rebind/hide.
 */
internal class SceneModelWorker(
    private val createRunner: () -> Places365LiteRtRunner,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
) : AutoCloseable {
    private val throttle = SceneInferenceThrottle()
    private val generation = AtomicLong()
    @Volatile private var inFlight = false
    @Volatile private var closed = false
    @Volatile private var unavailable = false
    private var runner: Places365LiteRtRunner? = null

    @Synchronized
    fun offer(
        sampledAtMillis: Long,
        enabled: Boolean,
        prepareInput: () -> ByteBuffer?,
        onResult: (SceneModelPrediction?) -> Unit
    ): Boolean {
        if (closed || unavailable || !enabled || inFlight ||
            !throttle.shouldStart(sampledAtMillis, enabled, inFlight)) return false
        val input = prepareInput() ?: return false
        require(input.isDirect && input.remaining() == InputBytes)
        val snapshot = ByteBuffer.allocateDirect(InputBytes).order(ByteOrder.nativeOrder())
        snapshot.put(input.duplicate())
        snapshot.flip()
        val ticket = generation.get()
        inFlight = true
        executor.execute {
            try {
                if (closed || ticket != generation.get()) return@execute
                val active = runner ?: runCatching { createRunner() }.getOrNull()?.also { runner = it }
                if (active == null) {
                    unavailable = true
                    if (!closed && ticket == generation.get()) onResult(null)
                    return@execute
                }
                val result = try {
                    active.predict(snapshot, sampledAtMillis)
                } catch (_: Exception) {
                    unavailable = true
                    runner = null
                    runCatching { active.close() }
                    null
                }
                if (!closed && ticket == generation.get()) onResult(result)
            } catch (_: Exception) {
                unavailable = true
                if (!closed && ticket == generation.get()) onResult(null)
            } finally {
                inFlight = false
            }
        }
        return true
    }

    @Synchronized
    fun reset() {
        generation.incrementAndGet()
        throttle.reset()
    }

    override fun close() {
        synchronized(this) {
            if (closed) return
            closed = true
            generation.incrementAndGet()
        }
        executor.execute {
            runner?.close()
            runner = null
        }
        executor.shutdown()
    }

    private companion object { const val InputBytes = 224 * 224 * 3 * Float.SIZE_BYTES }
}
