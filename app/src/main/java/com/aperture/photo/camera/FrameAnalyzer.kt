package com.aperture.photo.camera

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

internal class FrameAnalyzer(
    private val mirrored: Boolean,
    private val shootingMode: () -> ShootingMode,
    private val sceneAssist: () -> Boolean,
    private val onScene: (ShootingMode, Boolean, SceneReading?) -> Unit
) : ImageAnalysis.Analyzer {
    private var lastFrame = 0L
    private var previousMode: ShootingMode? = null
    private var previousAssist = false
    private val samples = IntArray(Size * Size)
    private val detailTracker = DetailTracker()
    private val faceTracker = PortraitTracker()
    private val portraitDetector by lazy { PortraitDetector() }

    override fun analyze(image: ImageProxy) {
        val mode = shootingMode()
        val assist = sceneAssist()
        try {
            val now = SystemClock.elapsedRealtime()
            val detectFaces = mode == ShootingMode.PORTRAIT || assist
            val interval = if (detectFaces) 350 else 200
            val changed = mode != previousMode || assist != previousAssist
            if (!changed && now - lastFrame < interval) return
            if (now - lastFrame >= SceneReading.MaxAgeMillis || changed) {
                detailTracker.update(null)
                faceTracker.update(null)
            }
            lastFrame = now
            previousMode = mode
            previousAssist = assist
            val crop = image.cropRect
            val plane = image.planes.firstOrNull()
            val frame = plane?.let {
                LumaFrame(it.buffer, image.width, image.height, it.rowStride, it.pixelStride,
                    crop.left, crop.top, crop.right, crop.bottom, image.imageInfo.rotationDegrees)
            }
            if (frame == null || !frame.isValid) {
                invalidate(mode, assist)
                return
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
                portraitGroup = portrait?.group)
            onScene(mode, assist, SceneReading(tracked, now))
        } catch (_: RuntimeException) {
            invalidate(mode, assist)
        } finally {
            image.close()
        }
    }

    private fun invalidate(mode: ShootingMode, assist: Boolean) {
        detailTracker.update(null)
        faceTracker.update(null)
        onScene(mode, assist, null)
    }

    private companion object { const val Size = 40 }
}
