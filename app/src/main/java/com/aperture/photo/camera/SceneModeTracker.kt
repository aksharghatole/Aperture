package com.aperture.photo.camera

internal enum class SceneModeSuggestion(val mode: ShootingMode, val reason: String) {
    PEOPLE(ShootingMode.PORTRAIT, "Stable frontal eye or group evidence. Try portrait framing."),
    DIM(ShootingMode.NIGHT, "The preview is consistently dark. Try Night if the subject is still.")
}

/** Conservative suggestions, not general object recognition or automatic mode switching. */
internal object SceneModePolicy {
    fun classify(scene: Scene): SceneModeSuggestion? {
        val portraitThreshold = if (scene.portraitGroup != null) PortraitFraming.MinGroupConfidence
            else PortraitFraming.MinSingleConfidence
        if ((scene.portraitEyes != null || scene.portraitGroup != null) &&
            scene.portraitConfidence?.let { it.isFinite() && it in portraitThreshold..1f } == true) {
            return SceneModeSuggestion.PEOPLE
        }
        if (scene.brightness in 0..55 && scene.shadowFraction in .65f..1f &&
            scene.highlightFraction in 0f..0.12f)
            return SceneModeSuggestion.DIM
        return null
    }
}

internal class SceneModeTracker {
    private var lastAt: Long? = null
    private var previous: SceneModeSuggestion? = null
    private var count = 0
    fun clear() { lastAt = null; previous = null; count = 0 }
    fun update(reading: SceneReading?, now: Long): SceneModeSuggestion? {
        val fresh = SceneReading.accept(reading, now) ?: run { clear(); return null }
        val last = lastAt
        if (last != null && (fresh.sampledAtMillis < last ||
                fresh.sampledAtMillis - last >= SceneReading.MaxAgeMillis)) clear()
        if (lastAt == fresh.sampledAtMillis) return previous.takeIf { count >= RequiredFrames }
        val next = SceneModePolicy.classify(fresh.scene)
        count = if (next == null) 0 else if (next == previous) (count + 1).coerceAtMost(RequiredFrames) else 1
        previous = next
        lastAt = fresh.sampledAtMillis
        return next.takeIf { count >= RequiredFrames }
    }
    companion object { const val RequiredFrames = 3 }
}
