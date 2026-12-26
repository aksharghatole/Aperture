package com.aperture.photo.camera

/**
 * One prioritized, explainable recommendation assembled from the live camera signals.
 *
 * This is deliberately a policy model, not a second image classifier: scene semantics come from
 * the confidence-gated SceneReading pipeline, while exposure and motion remain separately measured.
 * Every reading is freshness checked here because UI state can outlive the frame that produced it.
 */
internal data class LivePhotographyAdvice(
    val title: String,
    val explanation: String,
    val observedSettings: String? = null,
    val recommendedSettings: String? = null,
    val exposureCompensationTarget: Int? = null,
    val manualExposureTarget: ManualExposure? = null
)

internal object LivePhotographyAdvisor {
    fun advise(
        mode: ShootingMode,
        operatingMode: CameraOperatingMode,
        reading: SceneReading?,
        preview: PreviewSettings?,
        exposureSuggestion: ExposureSuggestion?,
        compensation: ExposureCompensation?,
        capabilities: CameraCapabilities?,
        proSettings: ProSettings,
        phoneSteadiness: Steadiness,
        nowMillis: Long,
        manualExposureAllowed: Boolean = true,
        subjectMotion: SubjectMotionEvidence? = null
    ): LivePhotographyAdvice? {
        val freshReading = SceneReading.accept(reading, nowMillis)
        val freshPreview = preview?.takeIf {
            it.fresh(nowMillis) && (it.iso == null || it.iso > 0) &&
                (it.exposureNanos == null || it.exposureNanos > 0L)
        }
        if (freshReading == null && freshPreview == null) return null

        val observed = listOfNotNull(
            freshPreview?.shutterLabel(),
            freshPreview?.iso?.let { "ISO $it" }
        ).takeIf { it.isNotEmpty() }?.joinToString(" · ")

        // Never present an automatic replacement for a photographer's active Pro exposure.
        if (operatingMode == CameraOperatingMode.PRO && proSettings.exposure != null) {
            return LivePhotographyAdvice(
                title = "Manual exposure is active",
                explanation = "Aperture is observing the preview, but it will not replace your ISO or shutter choice.",
                observedSettings = observed
            )
        }

        val scene = freshReading?.scene
        val previewMotion = scene?.previewMotion
        val repeatedPreviewMotion = previewMotion?.let {
            it.substantialChange && it.consecutiveChanges >= 3
        } == true
        val shutterNanos = freshPreview?.exposureNanos
        val slowForMode = SettingsCoach.isSlowForHandheld(mode, shutterNanos)
        val phoneMoving = phoneSteadiness == Steadiness.MOVING

        val freshSubjectMotion = subjectMotion?.takeIf {
            phoneSteadiness == Steadiness.STEADY &&
                it.sampledAtMillis >= 0L && nowMillis >= it.sampledAtMillis &&
                nowMillis - it.sampledAtMillis < SubjectDetectionPolicy.MaxAgeMillis &&
                it.category.lowercase() in SubjectDetectionPolicy.MotionRelevantCategories &&
                it.confidence.isFinite() && it.confidence >= SubjectDetectionPolicy.MinimumConfidence &&
                it.agreeingIntervals >= 2 && it.displacement.isFinite() && it.displacement > 0f
        }
        if (freshSubjectMotion != null) {
            val category = freshSubjectMotion.category
            val targetShutter = SettingsCoach.subjectMotionShutterNanos(category)
            val range = capabilities?.pro?.exposure
            val metered = if (manualExposureAllowed) range?.let {
                SettingsCoach.previewExposure(freshPreview, it, nowMillis)
            } else null
            val faster = if (operatingMode == CameraOperatingMode.PRO && metered != null && range != null) {
                SettingsCoach.subjectMotionExposure(category, metered, range)
            } else null
            val targetLabel = faster?.let { "${shutterLabel(it.shutterNanos)} · ISO ${it.iso}" }
                ?: "Start around ${shutterLabel(targetShutter)}"
            return LivePhotographyAdvice(
                title = "Moving $category detected",
                explanation = "The same $category track moved across multiple fresh frames while the phone sensors reported steady. A faster shutter is a useful starting point to freeze motion; add light if the lens cannot maintain exposure.",
                observedSettings = observed,
                recommendedSettings = targetLabel,
                manualExposureTarget = faster
            )
        }

        // Shutter risk comes before brightness. Lifting a dark preview with a long exposure can
        // make motion blur worse, so recommend a motion-safe starting point first.
        if (slowForMode && (phoneMoving || repeatedPreviewMotion || mode != ShootingMode.NIGHT)) {
            val range = capabilities?.pro?.exposure
            val metered = if (manualExposureAllowed) {
                range?.let { SettingsCoach.previewExposure(freshPreview, it, nowMillis) }
            } else null
            val faster = if (operatingMode == CameraOperatingMode.PRO && metered != null && range != null) {
                SettingsCoach.handheldExposure(mode, metered, range)
            } else null
            val reason = when {
                phoneMoving -> "The phone is moving and the current shutter is slower than this mode's handheld starting point."
                repeatedPreviewMotion -> "The preview keeps changing. It may be subject motion or camera movement; this signal cannot reliably tell which."
                else -> "The current shutter is slower than this mode's handheld starting point."
            }
            val recommendation = faster?.let {
                "${shutterLabel(it.shutterNanos)} · ISO ${it.iso}"
            } ?: SettingsCoach.advise(mode, freshPreview, nowMillis).shutterTarget
            val detail = if (faster != null) {
                "A faster shutter can reduce motion blur. The proposed ISO compensates for the shorter exposure within this lens's reported range."
            } else {
                "Try more light, brace the phone, or wait for a still moment. A faster shutter may need higher ISO and can add noise."
            }
            return LivePhotographyAdvice(
                title = "Prioritize a safer shutter",
                explanation = "$reason $detail",
                observedSettings = observed,
                recommendedSettings = recommendation,
                manualExposureTarget = faster
            )
        }

        // A stability result has no independent clock; it is valid only with its source reading.
        val stableExposure = exposureSuggestion.takeIf { freshReading != null }
        if (stableExposure == ExposureSuggestion.DARK || stableExposure == ExposureSuggestion.BRIGHT) {
            val darkAndAtRisk = stableExposure == ExposureSuggestion.DARK &&
                (repeatedPreviewMotion || phoneMoving || slowForMode)
            if (darkAndAtRisk) {
                return LivePhotographyAdvice(
                    title = "Protect sharpness before brightening",
                    explanation = "The preview is dark, but movement or a slow shutter makes a brightness boost more likely to blur the shot. Add light, steady the phone, or wait for a still moment first.",
                    observedSettings = observed,
                    recommendedSettings = SettingsCoach.advise(mode, freshPreview, nowMillis).shutterTarget
                )
            }

            // Automatic mode's target is anchored to native 3A; Guided/Pro uses the current index.
            val automatic = operatingMode == CameraOperatingMode.INTELLIGENT_AUTO
            val target = SmartExposure.target(stableExposure, compensation, automatic)
            if (target != null) {
                val ev = compensation?.stepEv?.let { target * it }
                val action = when (stableExposure) {
                    ExposureSuggestion.DARK -> "Lift the preview carefully"
                    ExposureSuggestion.BRIGHT -> "Protect bright detail"
                    else -> "Review exposure"
                }
                val label = ev?.takeIf { it.isFinite() }?.let { "${"%+.1f".format(java.util.Locale.US, it)} EV" }
                return LivePhotographyAdvice(
                    title = action,
                    explanation = if (stableExposure == ExposureSuggestion.DARK) {
                        "Three fresh preview samples indicate a dark scene without a strong motion warning. A small, reversible exposure-compensation step is available."
                    } else {
                        "Three fresh preview samples indicate bright areas that may lose detail. A small, reversible exposure-compensation step is available."
                    },
                    observedSettings = observed,
                    recommendedSettings = label,
                    exposureCompensationTarget = target
                )
            }
        }

        val iso = freshPreview?.iso
        if (iso != null && iso >= 1600 && mode != ShootingMode.NIGHT) {
            return LivePhotographyAdvice(
                title = "Watch high ISO noise",
                explanation = "The live preview is using ISO $iso. Fine detail may look grainier; add light before slowing the shutter when the subject is moving.",
                observedSettings = observed,
                recommendedSettings = "Add soft light or keep the subject still before using a slower shutter."
            )
        }

        val sceneMatch = scene?.let { SceneModePolicy.classify(it, freshReading?.semanticLabel) }
        if (sceneMatch != null) {
            return LivePhotographyAdvice(
                title = "Scene match · ${sceneMatch.mode.title}",
                explanation = sceneMatch.reason,
                observedSettings = observed,
                recommendedSettings = SettingsCoach.advise(sceneMatch.mode, freshPreview, nowMillis).shutterTarget
            )
        }

        return null
    }
}
