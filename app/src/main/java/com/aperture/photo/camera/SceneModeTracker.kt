package com.aperture.photo.camera

internal enum class SceneModeSuggestion(val mode: ShootingMode, val reason: String) {
    PEOPLE(ShootingMode.PORTRAIT, "Stable frontal eye or group evidence. Try portrait framing."),
    DIM(ShootingMode.NIGHT, "The preview is consistently dark. Try Night if the subject is still."),
    LANDSCAPE(ShootingMode.LANDSCAPE, "Landscape scene detected. Check the horizon and keep the camera level."),
    ARCHITECTURE(ShootingMode.ARCHITECTURE, "Architecture detected. Keep vertical lines straight and watch the edges."),
    FOOD(ShootingMode.FOOD, "Food scene detected. Try softer side light and keep the main dish clear."),
    STREET(ShootingMode.STREET, "Street scene detected. Watch the background and wait for a clean moment.")
}

/** Only stable face, measured-light, or semantic-model evidence can suggest a specialized mode. */
internal object SceneModePolicy {
    fun classify(scene: Scene, semanticLabel: String? = null): SceneModeSuggestion? {
        val portraitThreshold = if (scene.portraitGroup != null) PortraitFraming.MinGroupConfidence
            else PortraitFraming.MinSingleConfidence
        if ((scene.portraitEyes != null || scene.portraitGroup != null) &&
            scene.portraitConfidence?.let { it.isFinite() && it in portraitThreshold..1f } == true) {
            return SceneModeSuggestion.PEOPLE
        }
        when (semanticLabel) {
            "landscape" -> return SceneModeSuggestion.LANDSCAPE
            "architecture" -> return SceneModeSuggestion.ARCHITECTURE
            "food" -> return SceneModeSuggestion.FOOD
            "street" -> return SceneModeSuggestion.STREET
        }
        // Near-black frames may indicate an obstructed lens, not a night scene.
        if (scene.brightness in 8..55 && scene.shadowFraction in .65f..1f &&
            scene.highlightFraction in 0f..0.12f)
            return SceneModeSuggestion.DIM
        return null
    }

}

internal class SceneModeTracker {
    private var lastAt: Long? = null
    private var previous: SceneModeSuggestion? = null
    private var count = 0
    private companion object {
        // Ignore near-duplicate frames; the analyzer normally samples at 200–350 ms.
        const val MinimumSampleIntervalMillis = 150L
    }
    fun clear() { lastAt = null; previous = null; count = 0 }

    fun update(reading: SceneReading?, now: Long): SceneModeSuggestion? {
        observe(reading, now)
        return previous.takeIf { count >= 3 }
    }

    fun automaticMode(reading: SceneReading?, now: Long): ShootingMode? {
        observe(reading, now)
        return when {
            previous != null && count >= 4 -> previous?.mode
            previous == null && count >= 5 -> ShootingMode.STREET
            else -> null
        }
    }

    private fun observe(reading: SceneReading?, now: Long) {
        val fresh = SceneReading.accept(reading, now)
        if (fresh == null) {
            clear()
            return
        }
        val last = lastAt
        if (last != null) {
            val elapsed = fresh.sampledAtMillis - last
            if (elapsed < 0L) {
                clear()
                return
            }
            if (elapsed == 0L || elapsed < MinimumSampleIntervalMillis) return
            if (elapsed >= SceneReading.MaxAgeMillis) clear()
        }
        val next = SceneModePolicy.classify(fresh.scene, reading?.semanticLabel)
        count = if (next == previous) (count + 1).coerceAtMost(5) else 1
        previous = next
        lastAt = fresh.sampledAtMillis
    }
}
