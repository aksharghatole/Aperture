package com.aperture.photo.camera

/** State of the manufacturer HDR extension for the currently bound camera. */
internal data class HdrState(
    val available: Boolean = false,
    val active: Boolean = false,
    val message: String? = null
)

/** A capture started before a pause or rebind cannot be published by a late callback. */
internal class HdrCaptureGuard {
    private var generation = 0L

    fun start(previewReady: Boolean, resumed: Boolean): Long? =
        generation.takeIf { previewReady && resumed }

    fun accepts(token: Long): Boolean = generation == token

    fun invalidate() {
        generation++
    }
}
