package com.aperture.photo.camera

import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

/**
 * Places365 reference preprocessing: center-crop to square, resize to 224x224,
 * YUV_420_888 -> RGB [0,1], ImageNet normalization, then NCHW planar tensor.
 *
 * The model itself runs on SceneModelWorker's background executor. Conversion happens only
 * after the one-second inference throttle admits a frame.
 */
internal object Places365ImagePreprocessor {
    private const val Size = 224
    private const val Pixels = Size * Size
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
        val squareSize = minOf(rotatedWidth, rotatedHeight)
        val squareLeft = (rotatedWidth - squareSize) / 2f
        val squareTop = (rotatedHeight - squareSize) / 2f
        val redValues = FloatArray(Pixels)
        val greenValues = FloatArray(Pixels)
        val blueValues = FloatArray(Pixels)
        val chromaWidth = (image.width + 1) / 2
        val chromaHeight = (image.height + 1) / 2

        for (outY in 0 until Size) {
            val localY = ((outY + .5f) * squareSize / Size - .5f).coerceIn(0f, (squareSize - 1).toFloat())
            for (outX in 0 until Size) {
                var localX = ((outX + .5f) * squareSize / Size - .5f).coerceIn(0f, (squareSize - 1).toFloat())
                if (mirrored) localX = squareSize - 1f - localX
                val rx = squareLeft + localX
                val ry = squareTop + localY
                val (sx, sy) = when (rotation) {
                    90 -> (crop.left + ry) to (crop.top + sourceHeight - 1f - rx)
                    180 -> (crop.left + sourceWidth - 1f - rx) to (crop.top + sourceHeight - 1f - ry)
                    270 -> (crop.left + sourceWidth - 1f - ry) to (crop.top + rx)
                    else -> (crop.left + rx) to (crop.top + ry)
                }
                val yy = samplePlane(yBuffer, yBase, sx, sy, y.rowStride, y.pixelStride,
                    image.width, image.height)
                val uu = samplePlane(uBuffer, uBase, sx / 2f, sy / 2f, u.rowStride, u.pixelStride,
                    chromaWidth, chromaHeight) - 128f
                val vv = samplePlane(vBuffer, vBase, sx / 2f, sy / 2f, v.rowStride, v.pixelStride,
                    chromaWidth, chromaHeight) - 128f
                val luma = (yy - 16f).coerceAtLeast(0f)
                val red = ((298f * luma + 409f * vv + 128f) / 256f).coerceIn(0f, 255f)
                val green = ((298f * luma - 100f * uu - 208f * vv + 128f) / 256f).coerceIn(0f, 255f)
                val blue = ((298f * luma + 516f * uu + 128f) / 256f).coerceIn(0f, 255f)
                val index = outY * Size + outX
                redValues[index] = red / 255f
                greenValues[index] = green / 255f
                blueValues[index] = blue / 255f
            }
        }

        val output = ByteBuffer.allocateDirect(Pixels * 3 * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        for (value in redValues) output.putFloat((value - Mean[0]) / Std[0])
        for (value in greenValues) output.putFloat((value - Mean[1]) / Std[1])
        for (value in blueValues) output.putFloat((value - Mean[2]) / Std[2])
        output.flip()
        return output
    }
}

/** Bilinear plane sampling with edge clamping and explicit row/pixel strides. */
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
