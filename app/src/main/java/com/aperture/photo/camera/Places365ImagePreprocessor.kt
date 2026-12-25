package com.aperture.photo.camera

import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

/**
 * Converts YUV_420_888 preview frames to the Places365 reference contract:
 * 224x224 RGB, [0,1] conversion, then ImageNet mean/std normalization, NHWC.
 *
 * Bilinear sampling matches the upstream image-resize intent while keeping preprocessing
 * allocation-bounded. Only one admitted frame per second is converted.
 */
internal object Places365ImagePreprocessor {
    private const val Size = 224
    private val Mean = floatArrayOf(.485f, .456f, .406f)
    private val Std = floatArrayOf(.229f, .224f, .225f)

    fun from(image: ImageProxy, mirrored: Boolean): ByteBuffer? {
        if (image.format != android.graphics.ImageFormat.YUV_420_888 || image.planes.size != 3) return null
        val crop = image.cropRect
        if (crop.width() < 2 || crop.height() < 2) return null
        val y = image.planes[0]
        val u = image.planes[1]
        val v = image.planes[2]
        val yBuffer = y.buffer.duplicate()
        val uBuffer = u.buffer.duplicate()
        val vBuffer = v.buffer.duplicate()
        val yBase = yBuffer.position()
        val uBase = uBuffer.position()
        val vBase = vBuffer.position()
        val rotation = ((image.imageInfo.rotationDegrees % 360) + 360) % 360
        if (rotation !in setOf(0, 90, 180, 270)) return null

        val sourceWidth = crop.width()
        val sourceHeight = crop.height()
        val rotatedWidth = if (rotation == 90 || rotation == 270) sourceHeight else sourceWidth
        val rotatedHeight = if (rotation == 90 || rotation == 270) sourceWidth else sourceHeight
        val output = ByteBuffer.allocateDirect(Size * Size * 3 * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())

        for (outY in 0 until Size) {
            val ry = ((outY + .5f) * rotatedHeight / Size - .5f).coerceIn(0f, (rotatedHeight - 1).toFloat())
            for (outX in 0 until Size) {
                var rx = ((outX + .5f) * rotatedWidth / Size - .5f).coerceIn(0f, (rotatedWidth - 1).toFloat())
                if (mirrored) rx = rotatedWidth - 1f - rx
                val (sx, sy) = when (rotation) {
                    90 -> (crop.left + ry) to (crop.top + sourceHeight - 1f - rx)
                    180 -> (crop.left + sourceWidth - 1f - rx) to (crop.top + sourceHeight - 1f - ry)
                    270 -> (crop.left + sourceWidth - 1f - ry) to (crop.top + rx)
                    else -> (crop.left + rx) to (crop.top + ry)
                }
                val yy = samplePlane(yBuffer, yBase, sx, sy, y.rowStride, y.pixelStride,
                    image.width - 1, image.height - 1)
                val chromaWidth = (image.width + 1) / 2
                val chromaHeight = (image.height + 1) / 2
                val uu = samplePlane(uBuffer, uBase, sx / 2f, sy / 2f, u.rowStride, u.pixelStride,
                    chromaWidth - 1, chromaHeight - 1) - 128f
                val vv = samplePlane(vBuffer, vBase, sx / 2f, sy / 2f, v.rowStride, v.pixelStride,
                    chromaWidth - 1, chromaHeight - 1) - 128f
                val luma = (yy - 16f).coerceAtLeast(0f)
                val red = ((298f * luma + 409f * vv + 128f) / 256f).toInt().coerceIn(0, 255)
                val green = ((298f * luma - 100f * uu - 208f * vv + 128f) / 256f).toInt().coerceIn(0, 255)
                val blue = ((298f * luma + 516f * uu + 128f) / 256f).toInt().coerceIn(0, 255)
                output.putFloat((red / 255f - Mean[0]) / Std[0])
                output.putFloat((green / 255f - Mean[1]) / Std[1])
                output.putFloat((blue / 255f - Mean[2]) / Std[2])
            }
        }
        output.flip()
        return output
    }

}

/** Bilinear plane sampling with edge clamping for the final row/column. */
internal fun samplePlane(
    buffer: ByteBuffer,
    base: Int,
    x: Float,
    y: Float,
    rowStride: Int,
    pixelStride: Int,
    width: Int,
    height: Int
): Float {
    require(width > 0 && height > 0)
    val boundedX = x.coerceIn(0f, (width - 1).toFloat())
    val boundedY = y.coerceIn(0f, (height - 1).toFloat())
    val x0 = floor(boundedX).toInt()
    val y0 = floor(boundedY).toInt()
    val x1 = (x0 + 1).coerceAtMost(width - 1)
    val y1 = (y0 + 1).coerceAtMost(height - 1)
    val fx = boundedX - x0
    val fy = boundedY - y0
    fun at(px: Int, py: Int): Float =
        (buffer.get(base + py * rowStride + px * pixelStride).toInt() and 0xff).toFloat()
    val top = at(x0, y0) * (1f - fx) + at(x1, y0) * fx
    val bottom = at(x0, y1) * (1f - fx) + at(x1, y1) * fx
    return top * (1f - fy) + bottom * fy
}
