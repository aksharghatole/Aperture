package com.aperture.photo.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

internal data class SubjectBoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val area: Float get() = (right - left).coerceAtLeast(0f) * (bottom - top).coerceAtLeast(0f)

    fun isValid(): Boolean =
        listOf(left, top, right, bottom).all { it.isFinite() && it in 0f..1f } &&
            right > left && bottom > top

    fun intersectionOverUnion(other: SubjectBoundingBox): Float {
        val intersectionWidth = (min(right, other.right) - max(left, other.left)).coerceAtLeast(0f)
        val intersectionHeight = (min(bottom, other.bottom) - max(top, other.top)).coerceAtLeast(0f)
        val intersection = intersectionWidth * intersectionHeight
        val union = area + other.area - intersection
        return if (union > 0f) intersection / union else 0f
    }
}

internal data class SubjectDetection(
    val category: String,
    val confidence: Float,
    val bounds: SubjectBoundingBox
) {
    fun isUsable(): Boolean = category.isNotBlank() &&
        confidence.isFinite() && confidence in SubjectDetectionPolicy.MinimumConfidence..1f &&
        bounds.isValid() && bounds.area >= SubjectDetectionPolicy.MinimumArea
}

internal data class SubjectDetectionReading(
    val detections: List<SubjectDetection>,
    val sampledAtMillis: Long
)

internal data class SubjectMotionEvidence(
    val category: String,
    val confidence: Float,
    val displacement: Float,
    val sampledAtMillis: Long,
    val agreeingIntervals: Int
)

internal object SubjectDetectionPolicy {
    const val MinimumConfidence = .62f
    const val MinimumArea = .003f
    const val MaxAgeMillis = 1_200L
    const val MinimumFrameIntervalMillis = 180L
    const val MaximumFrameGapMillis = 900L

    // COCO categories whose movement is useful for shutter coaching. Static objects remain
    // available for scene context but do not trigger a motion-freezing recommendation.
    val MotionRelevantCategories = setOf(
        "person", "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear",
        "zebra", "giraffe", "bicycle", "car", "motorcycle", "airplane", "bus", "train",
        "truck", "boat", "sports ball", "frisbee", "skateboard", "surfboard", "skis",
        "snowboard", "kite"
    )

    fun accept(reading: SubjectDetectionReading?, nowMillis: Long): SubjectDetectionReading? {
        reading ?: return null
        if (reading.sampledAtMillis < 0L || nowMillis < reading.sampledAtMillis ||
            nowMillis - reading.sampledAtMillis >= MaxAgeMillis) return null
        val detections = reading.detections.filter(SubjectDetection::isUsable)
        return reading.copy(detections = detections).takeIf { detections.isNotEmpty() }
    }
}

/**
 * Conservative subject tracker for a single salient COCO detection.
 *
 * It only reports movement when the IMU says the phone has been steady, the same class/box
 * can be associated across distinct fresh model frames, and movement survives multiple intervals.
 * Camera motion, stale data, low confidence, lost tracks, or ambiguous association all yield null.
 */
internal class SubjectMotionTracker(
    private val requiredMovingIntervals: Int = 2,
    private val minimumCenterDisplacement: Float = .025f,
    private val minimumScaleChange: Float = .12f
) {
    init {
        require(requiredMovingIntervals >= 2)
        require(minimumCenterDisplacement in 0f..1f)
        require(minimumScaleChange in 0f..1f)
    }

    private var previous: SubjectDetection? = null
    private var origin: SubjectDetection? = null
    private var previousAtMillis: Long? = null
    private var movingIntervals = 0
    private var nearOriginSamples = 0
    private var maximumDisplacement = 0f
    private var lastEvidence: SubjectMotionEvidence? = null

    fun clear() {
        previous = null
        origin = null
        previousAtMillis = null
        movingIntervals = 0
        nearOriginSamples = 0
        maximumDisplacement = 0f
        lastEvidence = null
    }

    fun update(
        reading: SceneReading?,
        phoneSteadiness: Steadiness,
        nowMillis: Long
    ): SubjectMotionEvidence? {
        val freshScene = SceneReading.accept(reading, nowMillis) ?: run { clear(); return null }
        val detectionReading = SubjectDetectionPolicy.accept(freshScene.subjectDetection, nowMillis)
            ?: run { clear(); return null }
        if (phoneSteadiness != Steadiness.STEADY || freshScene.scene.previewMotion?.let {
                // A large portion of the frame changing at once is ambiguous (slow pan, shake,
                // exposure flicker or several moving objects). Do not attribute it to one subject.
                it.substantialChange && it.meanResidual >= MinimumBroadFrameResidual &&
                    it.changedFraction >= MinimumBroadFrameChangeFraction
            } == true) {
            clear()
            return null
        }

        val candidates = detectionReading.detections
            .filter { it.category.lowercase() in SubjectDetectionPolicy.MotionRelevantCategories }
            .sortedByDescending { it.bounds.area * it.confidence }
        val prior = previous
        val priorAt = previousAtMillis
        val sampleAt = detectionReading.sampledAtMillis

        if (prior == null || priorAt == null) {
            seed(candidates.firstOrNull(), sampleAt)
            return null
        }
        if (sampleAt == priorAt) {
            return lastEvidence?.takeIf { nowMillis >= it.sampledAtMillis &&
                nowMillis - it.sampledAtMillis < SubjectDetectionPolicy.MaxAgeMillis }
        }
        if (sampleAt < priorAt) {
            clear()
            seed(candidates.firstOrNull(), sampleAt)
            return null
        }
        val elapsed = sampleAt - priorAt
        if (elapsed < SubjectDetectionPolicy.MinimumFrameIntervalMillis) return lastEvidence
        if (elapsed > SubjectDetectionPolicy.MaximumFrameGapMillis) {
            clear()
            seed(candidates.firstOrNull(), sampleAt)
            return null
        }

        val match = candidates
            .filter { it.category.equals(prior.category, ignoreCase = true) }
            .maxByOrNull { it.bounds.intersectionOverUnion(prior.bounds) }
        if (match == null || match.bounds.intersectionOverUnion(prior.bounds) < MinimumAssociationIoU) {
            clear()
            seed(candidates.firstOrNull(), sampleAt)
            return null
        }

        val anchor = origin ?: prior.also { origin = it }
        // Measure cumulative displacement from a stable anchor, not only frame-to-frame jitter.
        // An object that oscillates around the same position must not satisfy two "moving" intervals.
        val displacementFromAnchor = hypot(
            (match.bounds.centerX - anchor.bounds.centerX).toDouble(),
            (match.bounds.centerY - anchor.bounds.centerY).toDouble()
        ).toFloat()
        val scaleChangeFromAnchor = abs(ln((match.bounds.area / anchor.bounds.area).coerceAtLeast(.0001f)))
        val moved = displacementFromAnchor >= minimumCenterDisplacement ||
            scaleChangeFromAnchor >= minimumScaleChange
        if (moved) {
            movingIntervals = (movingIntervals + 1).coerceAtMost(requiredMovingIntervals)
            maximumDisplacement = max(maximumDisplacement, displacementFromAnchor)
            nearOriginSamples = 0
        } else {
            movingIntervals = 0
            maximumDisplacement = 0f
            if (displacementFromAnchor < minimumCenterDisplacement * .5f &&
                scaleChangeFromAnchor < minimumScaleChange * .5f) {
                nearOriginSamples++
                if (nearOriginSamples >= 2) {
                    origin = match
                    nearOriginSamples = 0
                }
            } else nearOriginSamples = 0
        }
        previous = match
        previousAtMillis = sampleAt
        lastEvidence = if (movingIntervals >= requiredMovingIntervals) {
            SubjectMotionEvidence(
                category = match.category,
                confidence = min(prior.confidence, match.confidence),
                displacement = maximumDisplacement,
                sampledAtMillis = sampleAt,
                agreeingIntervals = movingIntervals
            )
        } else null
        return lastEvidence
    }

    private fun seed(candidate: SubjectDetection?, sampledAtMillis: Long) {
        previous = candidate
        previousAtMillis = sampledAtMillis
    }

    private companion object {
        const val MinimumAssociationIoU = .12f
        const val MinimumBroadFrameResidual = 16f
        const val MinimumBroadFrameChangeFraction = .50f
    }
}

/** Frame and letterbox transform are created before CameraX closes the ImageProxy. */
internal data class SubjectDetectionFrame(
    val bitmap: Bitmap,
    val contentLeft: Int,
    val contentTop: Int,
    val contentWidth: Int,
    val contentHeight: Int
) {
    fun map(detections: List<ModelSubjectDetection>): List<SubjectDetection> =
        detections.mapNotNull { detection ->
            if (!detection.confidence.isFinite() || detection.confidence !in 0f..1f) return@mapNotNull null
            val left = ((detection.left * ModelSize - contentLeft) / contentWidth).coerceIn(0f, 1f)
            val top = ((detection.top * ModelSize - contentTop) / contentHeight).coerceIn(0f, 1f)
            val right = ((detection.right * ModelSize - contentLeft) / contentWidth).coerceIn(0f, 1f)
            val bottom = ((detection.bottom * ModelSize - contentTop) / contentHeight).coerceIn(0f, 1f)
            val box = SubjectBoundingBox(left, top, right, bottom)
            SubjectDetection(detection.category, detection.confidence, box).takeIf {
                it.isUsable() && it.bounds.area >= SubjectDetectionPolicy.MinimumArea
            }
        }

    companion object { const val ModelSize = 320 }
}

internal data class ModelSubjectDetection(
    val category: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/** Converts cropped/oriented YUV_420_888 into the model's square RGB bitmap with aspect-safe padding. */
internal object SubjectDetectionImagePreprocessor {
    fun from(image: ImageProxy, mirrored: Boolean): SubjectDetectionFrame? {
        if (image.format != ImageFormat.YUV_420_888 || image.planes.size != 3) return null
        val crop = image.cropRect
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val frame = LumaFrame(
            yPlane.buffer, image.width, image.height,
            yPlane.rowStride, yPlane.pixelStride,
            crop.left, crop.top, crop.right, crop.bottom,
            image.imageInfo.rotationDegrees
        )
        if (!frame.isValid) return null

        val y = PlaneReader(yPlane.buffer, yPlane.rowStride, yPlane.pixelStride)
        val u = PlaneReader(uPlane.buffer, uPlane.rowStride, uPlane.pixelStride)
        val v = PlaneReader(vPlane.buffer, vPlane.rowStride, vPlane.pixelStride)
        if (!y.valid(image.width, image.height) ||
            !u.valid((image.width + 1) / 2, (image.height + 1) / 2) ||
            !v.valid((image.width + 1) / 2, (image.height + 1) / 2)) return null

        val scale = min(
            SubjectDetectionFrame.ModelSize.toFloat() / frame.width,
            SubjectDetectionFrame.ModelSize.toFloat() / frame.height
        )
        val contentWidth = (frame.width * scale).toInt().coerceIn(1, SubjectDetectionFrame.ModelSize)
        val contentHeight = (frame.height * scale).toInt().coerceIn(1, SubjectDetectionFrame.ModelSize)
        val contentLeft = (SubjectDetectionFrame.ModelSize - contentWidth) / 2
        val contentTop = (SubjectDetectionFrame.ModelSize - contentHeight) / 2
        val pixels = IntArray(SubjectDetectionFrame.ModelSize * SubjectDetectionFrame.ModelSize) {
            LetterboxColor
        }

        for (row in 0 until contentHeight) {
            for (column in 0 until contentWidth) {
                val rgb = frame.sampleAt(column, row, contentWidth, contentHeight, mirrored) { sourceX, sourceY ->
                    yuvToArgb(
                        y.read(sourceX, sourceY),
                        u.read(sourceX / 2, sourceY / 2),
                        v.read(sourceX / 2, sourceY / 2)
                    )
                }
                pixels[(contentTop + row) * SubjectDetectionFrame.ModelSize + contentLeft + column] = rgb
            }
        }

        val bitmap = Bitmap.createBitmap(
            SubjectDetectionFrame.ModelSize, SubjectDetectionFrame.ModelSize, Bitmap.Config.ARGB_8888
        )
        bitmap.setPixels(pixels, 0, SubjectDetectionFrame.ModelSize, 0, 0,
            SubjectDetectionFrame.ModelSize, SubjectDetectionFrame.ModelSize)
        return SubjectDetectionFrame(bitmap, contentLeft, contentTop, contentWidth, contentHeight)
    }

    private fun yuvToArgb(yValue: Int, uValue: Int, vValue: Int): Int {
        val y = (yValue - 16).coerceAtLeast(0)
        val u = uValue - 128
        val v = vValue - 128
        val red = ((298 * y + 409 * v + 128) shr 8).coerceIn(0, 255)
        val green = ((298 * y - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
        val blue = ((298 * y + 516 * u + 128) shr 8).coerceIn(0, 255)
        return (0xff shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private class PlaneReader(buffer: ByteBuffer, private val rowStride: Int, private val pixelStride: Int) {
        private val source = buffer.duplicate()
        private val offset = source.position()

        fun valid(width: Int, height: Int): Boolean =
            width > 0 && height > 0 && rowStride > 0 && pixelStride > 0 &&
                (width - 1L) * pixelStride < rowStride &&
                offset + (height - 1L) * rowStride + (width - 1L) * pixelStride < source.limit()

        fun read(x: Int, y: Int): Int =
            source.get(offset + y * rowStride + x * pixelStride).toInt() and 0xff
    }

    private const val LetterboxColor = -8_355_712 // opaque neutral gray, near the model's zero-normalized input
}

internal interface SubjectObjectDetector : AutoCloseable {
    /** Execution backend selected by the runtime; exposed for on-device diagnostics. */
    val backendName: String get() = "CPU"

    fun detect(bitmap: Bitmap, timestampMillis: Long): List<ModelSubjectDetection>
}

internal object SubjectDetectionRuntime {
    /** MediaPipe lives in the opt-in source set so normal APKs pay no runtime or native-library cost. */
    fun createRunner(context: Context): SubjectObjectDetector {
        val factory = Class.forName("com.aperture.photo.camera.MediaPipeSubjectDetectionFactory")
        val create = factory.getMethod("create", Context::class.java)
        return create.invoke(null, context.applicationContext) as? SubjectObjectDetector
            ?: throw IllegalStateException("Subject detector factory returned an incompatible runner.")
    }
}

/**
 * Single-lane background detector. It accepts a new image only when idle, so old work is never
 * queued behind newer viewfinder frames. Lifecycle resets invalidate callbacks by generation.
 */
internal class SubjectObjectWorker(
    private val createRunner: () -> SubjectObjectDetector,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
) : AutoCloseable {
    private val generation = AtomicLong()
    @Volatile private var inFlight = false
    @Volatile private var closed = false
    @Volatile private var unavailable = false
    private var runner: SubjectObjectDetector? = null
    private var lastSubmittedAt = -1L

    @Synchronized
    fun offer(
        sampledAtMillis: Long,
        enabled: Boolean,
        prepareInput: () -> SubjectDetectionFrame?,
        onResult: (List<SubjectDetection>?, Long) -> Unit
    ): Boolean {
        if (closed || unavailable || !enabled || inFlight || sampledAtMillis < 0L ||
            (lastSubmittedAt >= 0L && sampledAtMillis - lastSubmittedAt < MinimumInferenceIntervalMillis)) return false
        val frame = try { prepareInput() } catch (_: Exception) { null } ?: return false
        val ticket = generation.get()
        inFlight = true
        lastSubmittedAt = sampledAtMillis
        try {
            executor.execute {
                try {
                    if (closed || ticket != generation.get()) return@execute
                    val active = runner ?: runCatching { createRunner() }.getOrNull()?.also { runner = it }
                    if (active == null) {
                        unavailable = true
                        if (!closed && ticket == generation.get()) onResult(null, sampledAtMillis)
                        return@execute
                    }
                    val modelResults = try {
                        active.detect(frame.bitmap, sampledAtMillis)
                    } catch (_: Exception) {
                        unavailable = true
                        runner = null
                        runCatching { active.close() }
                        null
                    }
                    if (!closed && ticket == generation.get()) {
                        onResult(modelResults?.let(frame::map), sampledAtMillis)
                    }
                } catch (_: Exception) {
                    unavailable = true
                    if (!closed && ticket == generation.get()) onResult(null, sampledAtMillis)
                } finally {
                    if (!frame.bitmap.isRecycled) frame.bitmap.recycle()
                    inFlight = false
                }
            }
        } catch (error: RuntimeException) {
            if (!frame.bitmap.isRecycled) frame.bitmap.recycle()
            inFlight = false
            throw error
        }
        return true
    }

    @Synchronized
    fun reset() {
        generation.incrementAndGet()
        lastSubmittedAt = -1L
    }

    override fun close() {
        synchronized(this) {
            if (closed) return
            closed = true
            generation.incrementAndGet()
        }
        executor.execute {
            runCatching { runner?.close() }
            runner = null
        }
        executor.shutdown()
    }

    private companion object { const val MinimumInferenceIntervalMillis = 500L }
}
