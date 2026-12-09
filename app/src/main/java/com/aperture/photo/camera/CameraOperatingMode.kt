package com.aperture.photo.camera

/** Top-level camera experience, separate from the photographer's scene or framing mode. */
internal enum class CameraOperatingMode(
    val title: String,
    val description: String,
    val exposureAssist: ExposureAssistMode
) {
    INTELLIGENT_AUTO(
        "Intelligent Auto",
        "The camera handles focus, exposure, and white balance. Aperture checks the light for one small exposure correction per shot.",
        ExposureAssistMode.AUTO
    ),
    GUIDED(
        "Guided",
        "Review scene and exposure advice, then choose whether to apply it.",
        ExposureAssistMode.GUIDED
    ),
    PRO(
        "Pro",
        "Adjust supported exposure compensation, focus, zoom and flash. ISO and shutter readings remain informational.",
        ExposureAssistMode.MANUAL
    );

    companion object {
        const val PreferenceKey = "camera_operating_mode"

        /** Missing or stale values select the safe native-auto experience. */
        fun fromPreference(value: String?): CameraOperatingMode =
            entries.firstOrNull { it.name == value } ?: INTELLIGENT_AUTO
    }
}
