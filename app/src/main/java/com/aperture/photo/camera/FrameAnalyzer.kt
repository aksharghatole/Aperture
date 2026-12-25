package com.aperture.photo.camera

import android.graphics.ImageFormat
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

internal class FrameAnalyzer(
    private val mirrored: Boolean,
    private val shootingMode: () -> ShootingMode,
    private val sceneAssist: () -> Boolean,
    private val portraitDetectionEnabled: () -> Boolean,
    private val referenceFrames: ReferenceFrameSampler,
    private val semanticWorker: SceneModelWorker? = null,
    private val semanticEnabled: () -> Boolean = { false },
    private val subjectWorker: SubjectObjectWorker? = null,
    private val subjectEnabled: () -> Boolean = { false },
    private val onScene: (ShootingMode, Boolean, Boolean, SceneReading?) -> Unit
) : ImageAnalysis.Analyzer {
    private var lastFrame = 0L
    private var previousMode: ShootingMode? = null
    private var previousAssist = false
    private var previousPortraitDetection = false
    private val samples = IntArray(Size * Size)
    private val detailTracker = DetailTracker()
    private val faceTracker = PortraitTracker()
    private val lightTracker = SubjectLightTracker()
    private val motionTracker = PreviewMotionTracker()
    private val semanticEvidence = SceneModelEvidenceTracker()
    private val semanticLock = Any()
    @Volatile private var semanticLabel: String? = null
    @Volatile private var semanticGeneration = 0L
    @Volatile private var subjectGeneration = 0L
    @Volatile private var latestSubjectDetection: SubjectDetectionReading? = null
    @Volatile private var latestReading: SceneReading? = null
    private val portraitDetector by lazy { PortraitDetector() }

    override fun analyze(image: ImageProxy) {
        val mode = shootingMode()
        val assist = sceneAssist()
        val portraitDetection = portraitDetectionEnabled()
        try {
            val now = SystemClock.elapsedRealtime()
            val detectFaces = mode == ShootingMode.PORTRAIT || assist || portraitDetection
            val interval = if (detectFaces) 350 else 200
            val changed = mode != previousMode || assist != previousAssist ||
                portraitDetection != previousPortraitDetection
            if (!changed && now - lastFrame < interval) return
            if (changed) {
                semanticGeneration++
                semanticWorker?.reset()
                subjectGeneration++
                subjectWorker?.reset()
                latestSubjectDetection = null
                synchronized(semanticLock) { semanticEvidence.clear() }
                semanticLabel = null
            }
            if (now - lastFrame >= SceneReading.MaxAgeMillis || changed) {
                detailTracker.update(null)
                faceTracker.update(null)
                lightTracker.update(null)
                motionTracker.clear()
            }
            lastFrame = now
            previousMode = mode
            previousAssist = assist
            previousPortraitDetection = portraitDetection
            val crop = image.cropRect
            val plane = image.planes.firstOrNull()
            val frame = plane?.let {
                LumaFrame(it.buffer, image.width, image.height, it.rowStride, it.pixelStride,
                    crop.left, crop.top, crop.right, crop.bottom, image.imageInfo.rotationDegrees)
            }
            if (frame == null || !frame.isValid) {
                invalidate(mode, assist, portraitDetection)
                return
            }
            referenceFrames.offer(frame, mirrored) {
                val planes = image.planes
                if (image.format != ImageFormat.YUV_420_888 || planes.size != 3) null
                else {
                    fun chroma(index: Int): ReferenceChromaPlane {
                        val plane = planes[index]
                        return ReferenceChromaPlane(plane.buffer, image.width, image.height, plane.rowStride, plane.pixelStride)
                    }
                    chroma(1) to chroma(2)
                }
            }
            for (y in 0 until Size) {
                for (x in 0 until Size) {
                    samples[y * Size + x] = frame.sample(x, y, Size, Size, mirrored)
                }
            }
            val scene = Composition.measure(samples, Size, Size)
            val portrait = if (detectFaces) {
                faceTracker.update(portraitDetector.detect(frame, mirrored))
            } else null
            val tracked = scene.copy(focus = detailTracker.update(scene.focus), portraitEyes = portrait?.eyes,
                portraitGroup = portrait?.group, portraitConfidence = portrait?.confidence,
                subjectLight = lightTracker.update(
                    portrait?.group?.let { SubjectLight.measure(samples, Size, Size, it) }
                        ?: portrait?.eyes?.let { SubjectLight.measure(samples, Size, Size, it) }),
                previewMotion = motionTracker.update(samples, now))
            val subjectDetection = SubjectDetectionPolicy.accept(latestSubjectDetection, now)
            val reading = SceneReading(tracked, now, semanticLabel, subjectDetection)
            latestReading = reading
            onScene(mode, assist, portraitDetection, reading)
            val generation = semanticGeneration
            semanticWorker?.offer(now, semanticEnabled(), {
                Places365ImagePreprocessor.from(image, mirrored)
            }) { prediction ->
                if (generation != semanticGeneration) return@offer
                val stableLabel = synchronized(semanticLock) {
                    semanticEvidence.update(prediction, SystemClock.elapsedRealtime())
                }
                semanticLabel = stableLabel
                latestReading?.let { current ->
                    onScene(mode, assist, portraitDetection, current.copy(semanticLabel = stableLabel))
                }
            }

            val detectionGeneration = subjectGeneration
            subjectWorker?.offer(now, subjectEnabled(), {
                runCatching { SubjectDetectionImagePreprocessor.from(image, mirrored) }.getOrNull()
            }) { detections, sampledAt ->
                if (detectionGeneration != subjectGeneration) return@offer
                val accepted = detections?.takeIf { it.isNotEmpty() }
                    ?.let { SubjectDetectionReading(it, sampledAt) }
                latestSubjectDetection = accepted
                latestReading?.let { current ->
                    val updated = current.copy(subjectDetection = accepted)
                    latestReading = updated
                    onScene(mode, assist, portraitDetection, updated)
                }
            }
        } catch (_: RuntimeException) {
            invalidate(mode, assist, portraitDetection)
        } finally {
            image.close()
        }
    }

    private fun invalidate(mode: ShootingMode, assist: Boolean, portraitDetection: Boolean) {
        detailTracker.update(null)
        faceTracker.update(null)
        lightTracker.update(null)
        motionTracker.clear()
        semanticGeneration++
        semanticWorker?.reset()
        subjectGeneration++
        subjectWorker?.reset()
        latestSubjectDetection = null
        synchronized(semanticLock) { semanticEvidence.clear() }
        semanticLabel = null
        latestReading = null
        onScene(mode, assist, portraitDetection, null)
    }

    private companion object { const val Size = 40 }
}
