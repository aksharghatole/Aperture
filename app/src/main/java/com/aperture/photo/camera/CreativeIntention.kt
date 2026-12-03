package com.aperture.photo.camera

import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe

internal enum class CreativeIntention(
    val title: String,
    val defaultFilm: Film?,
    val suggestedMode: ShootingMode?,
    val requiresEvidence: Boolean
) {
    NATURAL("Natural", Film.CLEAN, null, false),
    CINEMATIC("Cinematic", Film.DUSK, null, false),
    ACTION("Action", Film.CLEAN, ShootingMode.STREET, false),
    DETAIL("Detail", Film.CHROME, ShootingMode.MACRO, false),
    PORTRAIT("Portrait", Film.AMBER, ShootingMode.PORTRAIT, true),
    NIGHT("Night", Film.DUSK, ShootingMode.NIGHT, true),
    ANALOG("Analog", null, null, false);

    companion object {
        const val PreferenceKey = "creative_intention"
        fun fromPreference(value: String?): CreativeIntention =
            entries.firstOrNull { it.name == value } ?: NATURAL
    }
}

internal data class IntentionCameraCapabilities(
    val exposureCompensationSupported: Boolean?,
    val tapFocusSupported: Boolean?
)

internal data class CreativeIntentionDecision(
    val recipe: Recipe,
    val suggestedMode: ShootingMode?,
    val exposureCompensationAdviceAllowed: Boolean,
    val status: String
)

internal object CreativeIntentionPolicy {
    fun resolve(
        intention: CreativeIntention,
        selectedFilm: Film,
        capabilities: IntentionCameraCapabilities,
        hasConfidentSceneEvidence: Boolean
    ): CreativeIntentionDecision {
        val film = intention.defaultFilm ?: selectedFilm
        val exposureSupported = capabilities.exposureCompensationSupported == true
        val exposureAllowed = when (intention) {
            CreativeIntention.NATURAL, CreativeIntention.CINEMATIC, CreativeIntention.ANALOG -> exposureSupported
            CreativeIntention.ACTION, CreativeIntention.DETAIL, CreativeIntention.NIGHT -> false
            CreativeIntention.PORTRAIT -> hasConfidentSceneEvidence && exposureSupported
        }
        val evidenceReady = !intention.requiresEvidence || hasConfidentSceneEvidence
        val suggestedMode = intention.suggestedMode.takeIf { evidenceReady || !intention.requiresEvidence }
        val status = when (intention) {
            CreativeIntention.NATURAL -> if (exposureAllowed)
                "Natural look · Clean capture recipe · supported bounded exposure guidance is available."
            else "Natural look · Clean capture recipe · native camera exposure remains automatic."
            CreativeIntention.CINEMATIC -> if (exposureAllowed)
                "Cinematic look · Dusk capture recipe · supported bounded exposure guidance is available."
            else "Cinematic look · Dusk capture recipe · native camera exposure remains automatic."
            CreativeIntention.ACTION ->
                "Action priority · faster shutter control is not available; use bright light. Shutter remains automatic."
            CreativeIntention.DETAIL -> when (capabilities.tapFocusSupported) {
                true -> "Detail look · Chrome capture recipe · tap focus is supported; keep the camera steady."
                false -> "Detail look · Chrome capture recipe · tap focus is unavailable; keep the camera steady."
                null -> "Detail look · Chrome capture recipe · focus support is unknown; keep the camera steady."
            }
            CreativeIntention.PORTRAIT -> when {
                !hasConfidentSceneEvidence -> "Portrait intent is waiting for confident frontal-face evidence; general framing and native exposure remain active."
                exposureAllowed -> "Frontal-face evidence is stable · portrait framing is available with bounded exposure guidance."
                else -> "Frontal-face evidence is stable · portrait framing is available; native exposure remains automatic."
            }
            CreativeIntention.NIGHT -> if (hasConfidentSceneEvidence)
                "Stable low-light evidence supports Night guidance · native camera exposure preserves the scene."
            else "Night intent is waiting for stable low-light evidence; general framing and native exposure remain active."
            CreativeIntention.ANALOG -> if (exposureAllowed)
                "Analog look · selected film recipe is reversible; supported bounded exposure guidance is available."
            else "Analog look · selected film recipe is reversible; native camera exposure remains automatic."
        }
        return CreativeIntentionDecision(
            recipe = Recipe(film = film, vignette = film.vignette),
            suggestedMode = suggestedMode,
            exposureCompensationAdviceAllowed = exposureAllowed,
            status = status
        )
    }
}

/** Portrait evidence is already confidence-filtered; night needs three consistent dim-preview samples. */
internal class CreativeIntentionEvidenceTracker {
    private var intention: CreativeIntention? = null
    private var lastSampleAt: Long? = null
    private var count = 0

    fun clear() {
        intention = null
        lastSampleAt = null
        count = 0
    }

    fun update(intention: CreativeIntention, reading: SceneReading?, now: Long): Boolean {
        if (intention !in setOf(CreativeIntention.PORTRAIT, CreativeIntention.NIGHT)) {
            clear()
            return false
        }
        if (this.intention != intention) {
            clear()
            this.intention = intention
        }
        val fresh = SceneReading.accept(reading, now) ?: run { clear(); return false }
        val previousAt = lastSampleAt
        if (previousAt == fresh.sampledAtMillis) return count >= RequiredSamples
        if (previousAt != null && (fresh.sampledAtMillis < previousAt ||
                fresh.sampledAtMillis - previousAt >= SceneReading.MaxAgeMillis)) {
            count = 0
        }
        val evidence = when (intention) {
            CreativeIntention.PORTRAIT -> fresh.scene.portraitEyes != null || fresh.scene.portraitGroup != null
            CreativeIntention.NIGHT -> SceneModePolicy.classify(fresh.scene) == SceneModeSuggestion.DIM
            else -> false
        }
        count = if (evidence) (count + 1).coerceAtMost(RequiredSamples) else 0
        lastSampleAt = fresh.sampledAtMillis
        return count >= RequiredSamples
    }

    private companion object { const val RequiredSamples = 3 }
}
