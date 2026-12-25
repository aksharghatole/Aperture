package com.aperture.photo.camera

import android.graphics.Rect
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Converts a YUV_420_888 preview frame to the Places365 reference preprocessing contract:
 * direct 224x224 RGB float tensor, ImageNet mean/std normalization, NHWC channel order.
 *
 * The upstream Places365 reference pipeline resizes to 224x224, converts RGB to [0,1],
 * then applies ImageNet normalization. This runs synchronously only long enough to copy
 * one throttled frame; the model itself runs on SceneModelWorker's private executor.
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
            for (outX in 0 until Size) {
                var rx = ((outX + .5f) * rotatedWidth / Size).toInt().coerceIn(0, rotatedWidth - 1)
                val ry = ((outY + .5f) * rotatedHeight / Size).toInt().coerceIn(0, rotatedHeight - 1)
                if (mirrored) rx = rotatedWidth - 1 - rx
                val (sx, sy) = when (rotation) {
                    90 -> crop.left + ry to crop.top + sourceHeight - 1 - rx
                    180 -> crop.left + sourceWidth - 1 - rx to crop.top + sourceHeight - 1 - ry
                    270 -> crop.left + sourceWidth - 1 - ry to crop.top + rx
                    else -> crop.left + rx to crop.top + ry
                }
                val yy = yBuffer.get(yBase + sy * y.rowStride + sx * y.pixelStride).toInt() and 0xff
                val uu = (uBuffer.get(uBase + (sy / 2) * u.rowStride + (sx / 2) * u.pixelStride).toInt() and 0xff) - 128
                val vv = (vBuffer.get(vBase + (sy / 2) * v.rowStride + (sx / 2) * v.pixelStride).toInt() and 0xff) - 128
                val c = (yy - 16).coerceAtLeast(0)
                val red = ((298 * c + 409 * vv + 128) shr 8).coerceIn(0, 255)
                val green = ((298 * c - 100 * uu - 208 * vv + 128) shr 8).coerceIn(0, 255)
                val blue = ((298 * c + 516 * uu + 128) shr 8).coerceIn(0, 255)
                output.putFloat((red / 255f - Mean[0]) / Std[0])
                output.putFloat((green / 255f - Mean[1]) / Std[1])
                output.putFloat((blue / 255f - Mean[2]) / Std[2])
            }
        }
        output.flip()
        return output
    }
}
