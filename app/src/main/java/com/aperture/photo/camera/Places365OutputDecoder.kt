package com.aperture.photo.camera

/**
 * Decodes a Places365 logit vector into Aperture's smaller coaching taxonomy.
 *
 * Probabilities are summed by canonical category before ranking. This avoids treating two
 * Places365 labels that describe the same broad scene as competing evidence.
 */
internal object Places365OutputDecoder {
    fun decode(
        labels: List<String>,
        logits: FloatArray,
        sampledAtMillis: Long
    ): SceneModelPrediction? {
        if (labels.isEmpty() || labels.size != logits.size || sampledAtMillis < 0L) return null
        if (logits.any { !it.isFinite() }) return null

        val max = logits.maxOrNull() ?: return null
        val exponentials = DoubleArray(logits.size) { index ->
            kotlin.math.exp((logits[index] - max).toDouble())
        }
        val total = exponentials.sum()
        if (!total.isFinite() || total <= 0.0) return null

        val categoryScores = mutableMapOf<String, Double>()
        for (index in labels.indices) {
            val category = Places365LabelMapper.canonicalLabel(labels[index]) ?: continue
            categoryScores[category] = (categoryScores[category] ?: 0.0) + exponentials[index] / total
        }
        val ranked = categoryScores.entries.sortedByDescending { it.value }
        if (ranked.size < 2) return null
        return SceneModelPrediction(
            label = ranked[0].key,
            confidence = ranked[0].value.toFloat(),
            runnerUpConfidence = ranked[1].value.toFloat(),
            sampledAtMillis = sampledAtMillis
        )
    }
}
