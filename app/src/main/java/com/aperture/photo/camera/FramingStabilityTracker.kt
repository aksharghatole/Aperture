package com.aperture.photo.camera

import kotlin.math.hypot

/** Requires fresh, level, well-framed detail in three distinct preview samples after arming. */
internal class FramingStabilityTracker(
    private val armedAtMillis: Long,
    private val mode: ShootingMode,
    private val anchor: CompositionAnchor = CompositionAnchor.AUTO
) {
    private var previousReading: SceneReading? = null
    private var previousSubject: FocusRegion? = null
    private var stableCount = 0

    fun clear() {
        previousReading = null
        previousSubject = null
        stableCount = 0
    }

    fun update(reading: SceneReading?, roll: Float?, nowMillis: Long): Boolean {
        val fresh = SceneReading.accept(reading, nowMillis) ?: run { clear(); return false }
        if (fresh.sampledAtMillis < armedAtMillis) { clear(); return false }
        if (roll != null && !roll.isFinite()) {
            clear()
            return false
        }
        val previousTime = previousReading?.sampledAtMillis
        if (previousTime != null && (fresh.sampledAtMillis < previousTime ||
                (fresh.sampledAtMillis == previousTime && fresh != previousReading))) {
            clear()
            return false
        }
        if (previousTime != null && fresh.sampledAtMillis - previousTime >= SceneReading.MaxAgeMillis) clear()

        val scene = fresh.scene
        if (scene.previewMotion?.quietEnoughForCapture != true) {
            clear()
            return false
        }
        val subject = if (mode == ShootingMode.PORTRAIT) {
            scene.portraitGroup?.eyeCenter ?: scene.portraitEyes
        } else scene.focus
        val advice = Composition.advice(scene, roll, mode, analysisAvailable = true,
            anchor = anchor, manualSubject = false)
        if (subject == null || subject.x !in 0f..1f || subject.y !in 0f..1f || advice.cue != null) {
            clear()
            return false
        }
        if (previousTime == fresh.sampledAtMillis) return stableCount >= RequiredSamples

        val prior = previousSubject
        stableCount = if (prior != null && hypot(subject.x - prior.x, subject.y - prior.y) <= MaxSubjectShift) {
            (stableCount + 1).coerceAtMost(RequiredSamples)
        } else 1
        previousReading = fresh
        previousSubject = subject
        return stableCount >= RequiredSamples
    }

    fun isFreshlyStable(reading: SceneReading?, nowMillis: Long): Boolean {
        val fresh = SceneReading.accept(reading, nowMillis) ?: return false
        return fresh.scene.previewMotion?.quietEnoughForCapture == true &&
            stableCount >= RequiredSamples && previousReading == fresh
    }

    private companion object {
        const val RequiredSamples = 3
        const val MaxSubjectShift = .06f
    }
}
