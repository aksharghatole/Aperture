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
    fun allowsExposureChange(
        mode: CameraOperatingMode,
        exposureCompensationSupported: Boolean,
        autoCorrectionArmed: Boolean,
        source: ExposureRequestSource
    ): Boolean {
        if (!exposureCompensationSupported) return false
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
