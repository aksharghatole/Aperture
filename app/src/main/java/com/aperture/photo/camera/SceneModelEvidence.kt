package com.aperture.photo.camera

/**
 * A single-frame result from an offline scene model.
 *
 * Scores must be finite probabilities in [0, 1]. The runner-up score is kept
 * separately so a high top score cannot hide an ambiguous near-tie.
 */
internal data class SceneModelPrediction(
    val label: String,
    val confidence: Float,
    val runnerUpConfidence: Float,
    val sampledAtMillis: Long
)

/** Conservative policy for converting raw model output into usable scene evidence. */
internal object SceneModelEvidencePolicy {
    const val MinConfidence = .60f
    const val MinMargin = .15f
    const val MaxAgeMillis = 800L

    // Keep model classes explicit: unknown labels must never silently become camera modes.
    private val SupportedLabels = setOf(
        "portrait", "group", "landscape", "architecture", "food", "macro",
        "street", "action", "night", "pets", "backlit", "documents"
    )

    fun accept(prediction: SceneModelPrediction?, nowMillis: Long): SceneModelPrediction? {
        prediction ?: return null
        if (prediction.label !in SupportedLabels || prediction.sampledAtMillis < 0L) return null
        if (nowMillis < prediction.sampledAtMillis ||
            nowMillis - prediction.sampledAtMillis >= MaxAgeMillis) return null
        if (!prediction.confidence.isFinite() ||
            !prediction.runnerUpConfidence.isFinite()) return null
        if (prediction.confidence !in MinConfidence..1f ||
            prediction.runnerUpConfidence !in 0f..1f) return null
        if (prediction.confidence - prediction.runnerUpConfidence < MinMargin) return null
        return prediction
    }
}

/**
 * Requires multiple distinct, fresh, agreeing model predictions before exposing a label.
 * Any ambiguous, stale, out-of-order, or conflicting sample resets the evidence.
 */
internal class SceneModelEvidenceTracker(
    private val requiredSamples: Int = 3,
    private val maxGapMillis: Long = 700L
) {
    init {
        require(requiredSamples >= 2)
        require(maxGapMillis in 1L until SceneModelEvidencePolicy.MaxAgeMillis)
    }

    private var candidate: String? = null
    private var lastSampleAt: Long? = null
    private var count = 0

    fun clear() {
        candidate = null
        lastSampleAt = null
        count = 0
    }

    fun update(prediction: SceneModelPrediction?, nowMillis: Long): String? {
        val accepted = SceneModelEvidencePolicy.accept(prediction, nowMillis)
            ?: run { clear(); return null }
        val previousAt = lastSampleAt
        if (previousAt != null) {
            if (accepted.sampledAtMillis <= previousAt) {
                // An out-of-order or duplicate frame is not fresh evidence. Drop it
                // instead of allowing it to seed a new consensus sequence.
                clear()
                return null
            }
            if (accepted.sampledAtMillis - previousAt > maxGapMillis) clear()
        }
        if (lastSampleAt == accepted.sampledAtMillis) return null
        if (candidate == accepted.label) {
            count = (count + 1).coerceAtMost(requiredSamples)
        } else {
            candidate = accepted.label
            count = 1
        }
        lastSampleAt = accepted.sampledAtMillis
        return candidate.takeIf { count >= requiredSamples }
    }
}
