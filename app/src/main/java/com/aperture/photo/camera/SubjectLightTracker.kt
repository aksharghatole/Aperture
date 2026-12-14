package com.aperture.photo.camera

/** Publishes backlight evidence only after three consecutive analyzed frames. */
internal class SubjectLightTracker {
    private var count = 0

    fun update(light: SubjectLight?): SubjectLight? {
        if (light?.possibleBacklight != true) {
            count = 0
            return light
        }
        count = (count + 1).coerceAtMost(3)
        return light.takeIf { count == 3 }
    }
}
