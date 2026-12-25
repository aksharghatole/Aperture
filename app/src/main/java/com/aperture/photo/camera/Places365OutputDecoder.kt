package com.aperture.photo.camera

/**
 * Decodes a Places365 score vector into conservative scene evidence.
 *
 * Scores may be logits or probabilities; softmax normalizes either representation. The
 * caller supplies the exact ordered label file that belongs to the pinned model revision.
 */
internal object Places365OutputDecoder {
    fun decode(
        labels: List<String>,
        scores: FloatArray,
        sampledAtMillis: Long
    ): SceneModelPrediction? {
        if (labels.isEmpty() || labels.size != scores.size || sampledAtMillis < 0L) return null
        if (scores.any { !it.isFinite() }) return null

        val max = scores.maxOrNull() ?: return null
        val exponentials = FloatArray(scores.size) { index ->
            kotlin.math.exp((scores[index] - max).toDouble()).toFloat()
        }
        val total = exponentials.sum()
        if (!total.isFinite() || total <= 0f) return null

        var best = -1
        var second = -1
        for (index in exponentials.indices) {
            if (best < 0 || exponentials[index] > exponentials[best]) {
                second = best
                best = index
            } else if (second < 0 || exponentials[index] > exponentials[second]) {
                second = index
            }
        }
        if (best < 0 || second < 0) return null
        val canonical = Places365LabelMapper.canonicalLabel(labels[best]) ?: return null
        val runnerUpCanonical = Places365LabelMapper.canonicalLabel(labels[second])
        // If two distinct Places365 classes collapse into the same coaching category, the
        // aggregate evidence is not calibrated. Refuse it rather than reporting a false margin.
        if (runnerUpCanonical == canonical) return null
        return SceneModelPrediction(
            label = canonical,
            confidence = exponentials[best] / total,
            runnerUpConfidence = exponentials[second] / total,
            sampledAtMillis = sampledAtMillis
        )
    }
}
