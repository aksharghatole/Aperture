package com.aperture.photo.camera

internal data class CameraZoom(val ratio: Float = 1f, val minRatio: Float = 1f, val maxRatio: Float = 1f) {
    fun clamp(requested: Float): Float = requested.coerceIn(minRatio, maxRatio)

    val valid: Boolean get() = CameraZoomRange(minRatio, maxRatio).supported && ratio.isFinite() && ratio in minRatio..maxRatio

    fun request(requested: Float): Float? =
        if (valid && requested.isFinite() && requested > 0f) clamp(requested) else null

    fun presets(): List<Float> =
        if (valid) listOf(1f, 2f, 3f, 5f).filter { it in minRatio..maxRatio } else emptyList()
}
