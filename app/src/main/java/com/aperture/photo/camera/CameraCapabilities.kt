package com.aperture.photo.camera

internal data class CameraExposureRange(
    val minIndex: Int,
    val maxIndex: Int,
    val stepEv: Float
) {
    val minEv: Float get() = minIndex * stepEv
    val maxEv: Float get() = maxIndex * stepEv
    val supported: Boolean get() =
        minIndex < maxIndex && stepEv > 0f && stepEv.isFinite() && minEv.isFinite() && maxEv.isFinite()
}

internal data class CameraZoomRange(val minRatio: Float, val maxRatio: Float) {
    val supported: Boolean get() = minRatio.isFinite() && maxRatio.isFinite() && minRatio > 0f && maxRatio > minRatio
}

internal data class RawOutputSize(val width: Int, val height: Int) {
    val pixels: Long get() = width.toLong() * height
}

internal fun normalizeRawSizes(sizes: List<RawOutputSize>): List<RawOutputSize> =
    sizes.filter { it.width > 0 && it.height > 0 }.distinct()
        .sortedWith(compareByDescending<RawOutputSize> { it.pixels }.thenByDescending { it.width })

/** Capabilities observed for the currently bound lens and use-case combination. */
internal data class CameraCapabilities(
    val frameAnalysis: Boolean = false,
    val exposureCompensation: Boolean = false,
    val autofocusMetering: Boolean = false,
    val autoExposureMetering: Boolean = false,
    val flash: Boolean = false,
    val zoom: Boolean = false,
    val exposureRange: CameraExposureRange? = null,
    val zoomRange: CameraZoomRange? = null,
    val manualSensorReported: Boolean? = null,
    val whiteBalanceModes: List<String> = emptyList(),
    val pro: ProCapabilities = ProCapabilities(),
    val rawSensorReported: Boolean? = null,
    val rawOutputSizes: List<RawOutputSize> = emptyList()
) {
    /** Refreshes the zoom capability when CameraX publishes its initially asynchronous ZoomState. */
    fun withObservedZoomRange(range: CameraZoomRange): CameraCapabilities =
        copy(zoom = range.supported, zoomRange = range)

    /** The UI names the controls Pro can actually use instead of implying full manual sensor control. */
    fun proControlSummary(): String = buildList {
        if (exposureCompensation) add("exposure compensation")
        if (autofocusMetering) add("tap focus")
        if (zoom) add("zoom")
        if (flash) add("flash")
        if (pro.exposure != null) add("ISO and shutter speed")
        if (pro.whiteBalance.isNotEmpty()) add("white-balance presets")
        if (pro.maxFocusDiopters != null) add("manual focus")
    }.let { controls ->
        if (controls.isEmpty()) "This lens exposes no Pro controls."
        else "Available here: ${controls.joinToString(", ")}."
    }

    /** Details distinguish hardware metadata from controls Aperture currently applies. */
    fun hardwareSummary(): String? = buildList {
        exposureRange?.takeIf { it.supported }?.let {
            add("Exposure range: ${"%.1f".format(it.minEv)} to ${"%.1f".format(it.maxEv)} EV")
        }
        zoomRange?.takeIf { it.supported }?.let {
            add("Zoom range: ${"%.1f".format(it.minRatio)}–${"%.1f".format(it.maxRatio)}×")
        }
        when (rawSensorReported) {
            true -> {
                add("Camera2 reports RAW sensor capability; DNG capture is not enabled yet.")
                val sizes = normalizeRawSizes(rawOutputSizes)
                if (sizes.isEmpty()) add("RAW_SENSOR output sizes unavailable.")
                else add("RAW_SENSOR outputs: " + sizes.joinToString(", ") { "${it.width}×${it.height}" })
            }
            false -> add("Camera2 does not report RAW sensor capability.")
            null -> Unit
        }
        when (manualSensorReported) {
            true -> if (pro.exposure == null) add("Manual ISO and shutter request ranges are unavailable for this lens.")
            false -> add("Camera2 does not report manual sensor capability.")
            null -> Unit
        }
        if (whiteBalanceModes.isNotEmpty() && pro.whiteBalance.isEmpty()) {
            add("Camera2 white-balance modes: ${whiteBalanceModes.joinToString(", ")}.")
        }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
