package com.aperture.photo.camera

import kotlin.math.cos
import kotlin.math.sin

/** Offsets are fractions of the current viewfinder width and height. */
@ConsistentCopyVisibility
internal data class ReferenceAlignment private constructor(
    val x: Float, val y: Float, val scale: Float, val rotationDegrees: Float,
    val perspective: ReferencePerspective?
) {
    fun transform(
        pivotX: Float, pivotY: Float, panX: Float, panY: Float, zoom: Float,
        rotationChange: Float = 0f, viewAspect: Float = 1f
    ): ReferenceAlignment {
        if (!pivotX.isFinite() || !pivotY.isFinite() || !panX.isFinite() || !panY.isFinite() ||
            !zoom.isFinite() || zoom <= 0f || !rotationChange.isFinite() ||
            !viewAspect.isFinite() || viewAspect <= 0f) return this
        val nextScale = (scale * zoom).coerceIn(ScaleRange)
        val ratio = nextScale / scale
        val nextRotation = (rotationDegrees + rotationChange).coerceIn(RotationRange)
        val rotation = ScreenRotation(nextRotation - rotationDegrees)
        // Work in view-height units so a twist preserves the pivot in rectangular viewfinders.
        val dx = (x - pivotX) * viewAspect
        val dy = y - pivotY
        return of(
            pivotX + (rotation.cosine * dx - rotation.sine * dy) * ratio / viewAspect + panX,
            pivotY + (rotation.sine * dx + rotation.cosine * dy) * ratio + panY,
            nextScale, nextRotation, perspective
        )
    }

    fun bounds(imageWidth: Int, imageHeight: Int, viewWidth: Float, viewHeight: Float): ReferenceBounds {
        val cover = maxOf(viewWidth / imageWidth, viewHeight / imageHeight) * scale
        val width = imageWidth * cover
        val height = imageHeight * cover
        return ReferenceBounds(viewWidth * (.5f + x) - width / 2, viewHeight * (.5f + y) - height / 2,
            width, height)
    }

    companion object {
        val OffsetRange = -0.5f..0.5f
        val ScaleRange = .5f..3f
        val RotationRange = -30f..30f
        val Centered = ReferenceAlignment(0f, 0f, 1f, 0f, null)

        fun of(
            x: Float, y: Float, scale: Float, rotationDegrees: Float = 0f,
            perspective: ReferencePerspective? = null
        ) =
            ReferenceAlignment(x.coerceIn(OffsetRange), y.coerceIn(OffsetRange), scale.coerceIn(ScaleRange),
                rotationDegrees.coerceIn(RotationRange), perspective)
    }
}

internal data class ReferenceBounds(val left: Float, val top: Float, val width: Float, val height: Float)

/** Positive angles turn clockwise in view coordinates, where y increases downward. */
internal class ScreenRotation(degrees: Float) {
    private val radians = Math.toRadians(degrees.toDouble())
    val cosine = cos(radians).toFloat()
    val sine = sin(radians).toFloat()
}
