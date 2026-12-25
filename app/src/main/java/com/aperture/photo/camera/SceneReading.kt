package com.aperture.photo.camera

internal data class SceneReading(
    val scene: Scene,
    val sampledAtMillis: Long,
    /** Stable semantic label accepted from repeated fresh model predictions, if available. */
    val semanticLabel: String? = null,
    /** Latest asynchronous object detections, timestamped independently from the luma sample. */
    val subjectDetection: SubjectDetectionReading? = null
) {
    fun remainingMillis(nowMillis: Long): Long =
        if (sampledAtMillis < 0L || nowMillis < sampledAtMillis) 0L
        else (MaxAgeMillis - (nowMillis - sampledAtMillis)).coerceAtLeast(0L)

    companion object {
        const val MaxAgeMillis = 800L

        /** Preview timestamps use the non-negative monotonic elapsed-realtime clock. */
        fun accept(reading: SceneReading?, nowMillis: Long): SceneReading? =
            reading?.takeIf {
                nowMillis >= 0L && it.sampledAtMillis >= 0L &&
                    it.sampledAtMillis <= nowMillis && it.remainingMillis(nowMillis) > 0L
            }
    }
}
