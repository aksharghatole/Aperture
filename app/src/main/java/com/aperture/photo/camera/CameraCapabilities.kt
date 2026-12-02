package com.aperture.photo.camera

/** Capabilities observed for the currently bound lens and use-case combination. */
internal data class CameraCapabilities(
    val frameAnalysis: Boolean = false,
    val exposureCompensation: Boolean = false,
    val autofocusMetering: Boolean = false,
    val autoExposureMetering: Boolean = false,
    val flash: Boolean = false,
    val zoom: Boolean = false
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
}
