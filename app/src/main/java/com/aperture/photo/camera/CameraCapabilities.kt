package com.aperture.photo.camera

internal data class CameraExposureRange(
    val minIndex: Int,
    val maxIndex: Int,
    val stepEv: Float
) {
    val supported: Boolean get() = minIndex < maxIndex && stepEv > 0f && stepEv.isFinite()
}

internal data class CameraZoomRange(val minRatio: Float, val maxRatio: Float) {
    val supported: Boolean get() = minRatio.isFinite() && maxRatio.isFinite() && maxRatio > minRatio
}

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
    /** Hardware metadata only; this does not mean Aperture applies manual sensor requests. */
    val manualSensorReported: Boolean? = null,
    /** Camera2-reported options; Aperture still leaves preview and capture white balance automatic. */
    val whiteBalanceModes: List<String> = emptyList()
) {
    /** The UI names the controls Pro can actually use instead of implying full manual sensor control. */
    fun proControlSummary(): String = buildList {
        if (exposureCompensation) add("exposure compensation")
        if (autofocusMetering) add("tap focus")
        if (zoom) add("zoom")
        if (flash) add("flash")
    }.let { controls ->
        if (controls.isEmpty()) "This lens exposes no Pro controls."
        else "Available here: ${controls.joinToString(", ")}. ISO and shutter stay automatic."
    }

    /** Details distinguish hardware metadata from controls Aperture currently applies. */
    fun hardwareSummary(): String? = buildList {
        exposureRange?.takeIf { it.supported }?.let {
            add("Exposure range: ${"%.1f".format(it.minIndex * it.stepEv)} to ${"%.1f".format(it.maxIndex * it.stepEv)} EV")
        }
        zoomRange?.takeIf { it.supported }?.let {
            add("Zoom range: ${"%.1f".format(it.minRatio)}–${"%.1f".format(it.maxRatio)}×")
        }
        when (manualSensorReported) {
            true -> add("Camera2 reports manual sensor hardware; ISO and shutter controls remain read-only.")
            false -> add("Camera2 does not report manual sensor capability.")
            null -> Unit
        }
        if (whiteBalanceModes.isNotEmpty()) {
            add("Camera2 white-balance modes: ${whiteBalanceModes.joinToString(", ")}; capture stays automatic.")
        }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
