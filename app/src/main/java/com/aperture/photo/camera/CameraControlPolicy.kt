package com.aperture.photo.camera

/** Origins of exposure changes, kept separate so mode transitions cannot silently authorize each other. */
internal enum class ExposureRequestSource {
    AUTO_EVIDENCE,
    GUIDED_CONFIRMATION,
    PRO_CONTROL,
    RESET_FOR_INTELLIGENT_AUTO,
    LENS_REBIND_RESET
}

/** Central authorization for exposure compensation. Native camera 3A remains the capture baseline. */
internal object CameraControlPolicy {
    fun allowsTapFocus(capabilities: CameraCapabilities?): Boolean =
        capabilities?.autofocusMetering == true

    fun allowsTapFocus(
        capabilities: CameraCapabilities?,
        cameraReady: Boolean,
        proRequestPending: Boolean,
        manualFocusActive: Boolean
    ): Boolean = allowsTapFocus(capabilities) && cameraReady &&
        !proRequestPending && !manualFocusActive

    fun allowsZoom(capabilities: CameraCapabilities?): Boolean = capabilities?.zoom == true

    /** CameraX exposes one flash-unit capability; the request future still handles device-specific failures. */
    fun allowsFlash(capabilities: CameraCapabilities?): Boolean = capabilities?.flash == true

    fun allowsExposureChange(
        mode: CameraOperatingMode,
        exposureCompensationSupported: Boolean,
        autoCorrectionArmed: Boolean,
        source: ExposureRequestSource,
        proExposureOverrideActive: Boolean = false,
        proRequestPending: Boolean = false
    ): Boolean {
        if (!exposureCompensationSupported) return false
        // Do not race a new compensation request against manual ISO/shutter or
        // a pending Pro reset. A lens rebind is the one unconditional reset path.
        if (source != ExposureRequestSource.LENS_REBIND_RESET &&
            (proExposureOverrideActive || proRequestPending)) return false
        return when (source) {
            ExposureRequestSource.AUTO_EVIDENCE ->
                mode == CameraOperatingMode.INTELLIGENT_AUTO && autoCorrectionArmed
            ExposureRequestSource.GUIDED_CONFIRMATION -> mode == CameraOperatingMode.GUIDED
            ExposureRequestSource.PRO_CONTROL -> mode == CameraOperatingMode.PRO
            ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO ->
                mode == CameraOperatingMode.INTELLIGENT_AUTO
            ExposureRequestSource.LENS_REBIND_RESET -> true
        }
    }
}
