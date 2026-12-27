package com.aperture.photo.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.aperture.photo.BuildConfig
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector

private const val SUBJECT_DETECTOR_LOG_TAG = "ApertureSubjectDetector"

/** Reflection-loaded only in builds created with -PincludeSubjectDetectorModel=true. */
internal object MediaPipeSubjectDetectionFactory {
    /**
     * Prefer the Android GPU delegate on capable phones. Some drivers or model/operator
     * combinations reject GPU execution, so initialization and first-inference failures
     * both fall back to the CPU implementation.
     */
    @JvmStatic
    fun create(context: Context): SubjectObjectDetector {
        val appContext = context.applicationContext
        val modelAssetName = SubjectDetectorModel.AssetName
        val detector = if (isEmulator()) {
            // CI/desktop emulators do not provide a representative mobile GPU driver.
            MediaPipeSubjectObjectDetector(appContext, Delegate.CPU, modelAssetName)
        } else {
            AdaptiveMediaPipeSubjectObjectDetector(appContext, modelAssetName)
        }
        Log.i(SUBJECT_DETECTOR_LOG_TAG, "model=$modelAssetName backend=${detector.backendName}")
        return detector
    }

    internal fun isEmulator(): Boolean =
        Build.FINGERPRINT.startsWith("generic") ||
            Build.MODEL.contains("sdk_gphone", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true)

    /** Creates a fixed delegate for the opt-in on-device CPU/GPU comparison test. */
    internal fun createForBenchmark(
        context: Context,
        delegate: Delegate,
        modelAssetName: String = SubjectDetectorModel.AssetName
    ): SubjectObjectDetector =
        MediaPipeSubjectObjectDetector(context.applicationContext, delegate, modelAssetName)
}

private class AdaptiveMediaPipeSubjectObjectDetector(
    context: Context,
    private val modelAssetName: String
) : SubjectObjectDetector {
    private val appContext = context.applicationContext
    @Volatile private var active: SubjectObjectDetector = createGpuOrCpu()

    override val backendName: String
        get() = active.backendName

    override fun detect(bitmap: Bitmap, timestampMillis: Long): List<ModelSubjectDetection> {
        return try {
            active.detect(bitmap, timestampMillis)
        } catch (failure: RuntimeException) {
            retryOnCpu(bitmap, timestampMillis, failure)
        } catch (failure: LinkageError) {
            retryOnCpu(bitmap, timestampMillis, failure)
        }
    }

    @Synchronized
    private fun retryOnCpu(
        bitmap: Bitmap,
        timestampMillis: Long,
        gpuFailure: Throwable
    ): List<ModelSubjectDetection> {
        if (active.backendName != Delegate.GPU.name) throw gpuFailure
        val previous = active
        // Replace only after CPU construction succeeds, so a failed fallback remains visible.
        val cpu = MediaPipeSubjectObjectDetector(appContext, Delegate.CPU, modelAssetName)
        active = cpu
        Log.w(SUBJECT_DETECTOR_LOG_TAG, "GPU inference failed for $modelAssetName; switched to CPU", gpuFailure)
        runCatching { previous.close() }
        return cpu.detect(bitmap, timestampMillis)
    }

    private fun createGpuOrCpu(): SubjectObjectDetector {
        return try {
            MediaPipeSubjectObjectDetector(appContext, Delegate.GPU, modelAssetName)
        } catch (failure: RuntimeException) {
            Log.w(SUBJECT_DETECTOR_LOG_TAG, "GPU initialization failed for $modelAssetName; using CPU", failure)
            MediaPipeSubjectObjectDetector(appContext, Delegate.CPU, modelAssetName)
        } catch (failure: LinkageError) {
            Log.w(SUBJECT_DETECTOR_LOG_TAG, "GPU initialization failed for $modelAssetName; using CPU", failure)
            MediaPipeSubjectObjectDetector(appContext, Delegate.CPU, modelAssetName)
        }
    }

    override fun close() {
        active.close()
    }
}

private class MediaPipeSubjectObjectDetector(
    context: Context,
    delegate: Delegate,
    modelAssetName: String = SubjectDetectorModel.AssetName
) : SubjectObjectDetector {
    override val backendName: String = delegate.name

    private val detector: ObjectDetector = ObjectDetector.createFromOptions(
        context,
        ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(
                BaseOptions.builder()
                    .setModelAssetPath(modelAssetName)
                    .setDelegate(delegate)
                    .build()
            )
            .setRunningMode(RunningMode.VIDEO)
            .setScoreThreshold(SubjectDetectorModel.MinimumScore)
            .setMaxResults(SubjectDetectorModel.MaximumResults)
            .build()
    )

    override fun detect(bitmap: Bitmap, timestampMillis: Long): List<ModelSubjectDetection> {
        require(timestampMillis >= 0L)
        check(!bitmap.isRecycled) { "Cannot detect a recycled input bitmap" }
        // MPImage owns the Bitmap backing its container and may release it when closed. Never
        // transfer a camera/analyzer-owned bitmap into that container; use a private frame copy.
        val ownedBitmap = requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false)) {
            "Unable to copy the subject-detector input bitmap"
        }
        val image = BitmapImageBuilder(ownedBitmap).build()
        return try {
            detector.detectForVideo(image, timestampMillis).detections().mapNotNull { detection ->
                val category = detection.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
                val bounds = detection.boundingBox()
                val left = bounds.left / ownedBitmap.width.toFloat()
                val top = bounds.top / ownedBitmap.height.toFloat()
                val right = bounds.right / ownedBitmap.width.toFloat()
                val bottom = bounds.bottom / ownedBitmap.height.toFloat()
                if (right <= left || bottom <= top) null
                else ModelSubjectDetection(
                    category = category.categoryName(),
                    confidence = category.score(),
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom
                )
            }
        } finally {
            image.close()
        }
    }

    override fun close() {
        detector.close()
    }
}

internal object SubjectDetectorModel {
    const val Int8AssetName = "efficientdet_lite0_int8.tflite"
    const val Float16AssetName = "efficientdet_lite0_float16.tflite"

    /** Select float16 only for explicit opt-in builds; ordinary builds remain on INT8. */
    val AssetName: String
        get() = when (BuildConfig.SUBJECT_DETECTOR_MODEL) {
            "float16" -> Float16AssetName
            else -> Int8AssetName
        }

    const val MinimumScore = .62f
    const val MaximumResults = 8
}
