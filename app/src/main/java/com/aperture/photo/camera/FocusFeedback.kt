package com.aperture.photo.camera

enum class FocusStatus { PENDING, SUCCESS, FAILED, METERING, METERED, UNSUPPORTED }

data class FocusFeedback(
    val x: Float,
    val y: Float,
    val status: FocusStatus,
    val requestId: Int,
    val autofocus: Boolean,
    internal val requestedAt: Long = 0L
) {
    internal fun canAuthorizeCapture(now: Long): Boolean =
        status == FocusStatus.SUCCESS && now >= requestedAt && now - requestedAt < CaptureWindowMillis

    internal companion object {
        // Leave time for submitting the shutter before CameraX releases the tap-focus lock.
        const val CaptureWindowMillis = 4_500L
        const val CameraLockMillis = 5_000L
    }
}

/** Keeps asynchronous CameraX focus results attached to the latest visible tap. */
internal class FocusFeedbackTracker {
    private var requestId = 0
    private var active: FocusFeedback? = null

    fun request(x: Float, y: Float, autofocusSupported: Boolean, exposureMeteringSupported: Boolean,
        now: Long = 0L): FocusFeedback {
        require(x in 0f..1f && y in 0f..1f)
        val autofocus = autofocusSupported
        val status = when {
            autofocus -> FocusStatus.PENDING
            exposureMeteringSupported -> FocusStatus.METERING
            else -> FocusStatus.UNSUPPORTED
        }
        return FocusFeedback(x, y, status, ++requestId, autofocus, now).also { active = it }
    }

    fun canAuthorizeCapture(id: Int, now: Long): Boolean =
        active?.let { it.requestId == id && it.canAuthorizeCapture(now) } == true

    fun complete(id: Int, successful: Boolean, now: Long? = null): FocusFeedback? {
        val current = active?.takeIf {
            it.requestId == id && it.status in setOf(FocusStatus.PENDING, FocusStatus.METERING) &&
                (now == null || (now >= it.requestedAt &&
                    now - it.requestedAt < FocusFeedback.CameraLockMillis))
        } ?: return null
        val result = when {
            !successful -> FocusStatus.FAILED
            current.autofocus -> FocusStatus.SUCCESS
            else -> FocusStatus.METERED
        }
        return current.copy(status = result)
            .also { active = it }
    }

    fun clear() {
        requestId++
        active = null
    }
}
