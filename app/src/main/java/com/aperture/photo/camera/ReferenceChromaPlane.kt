package com.aperture.photo.camera

import java.nio.ByteBuffer

/** Reads a CameraX YUV_420_888 chroma plane with its own byte offset and strides. */
internal class ReferenceChromaPlane(
    buffer: ByteBuffer, width: Int, height: Int, private val rowStride: Int, private val pixelStride: Int
) {
    private val bytes = buffer.duplicate()
    private val start = bytes.position()
    private val columns = (width + 1L) / 2
    private val rows = (height + 1L) / 2
    val valid = columns > 0 && rows > 0 && rowStride > 0 && pixelStride > 0 &&
        (columns - 1) * pixelStride < rowStride &&
        start + (rows - 1) * rowStride + (columns - 1) * pixelStride < bytes.limit()

    fun sample(imageX: Int, imageY: Int): Int =
        bytes.get(start + (imageY / 2) * rowStride + (imageX / 2) * pixelStride).toInt() and 255
}
