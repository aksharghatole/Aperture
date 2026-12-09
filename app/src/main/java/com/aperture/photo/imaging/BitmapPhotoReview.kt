package com.aperture.photo.imaging

import android.graphics.Bitmap
import kotlin.math.roundToInt

internal fun samplePhotoReview(image: Bitmap): PhotoReview? {
    val scale = minOf(1.0, 128.0 / maxOf(image.width, image.height))
    val width = (image.width * scale).roundToInt().coerceAtLeast(1)
    val height = (image.height * scale).roundToInt().coerceAtLeast(1)
    val row = IntArray(image.width)
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        val sy = ((y + .5) * image.height / height).toInt().coerceIn(0, image.height - 1)
        image.getPixels(row, 0, image.width, 0, sy, image.width, 1)
        for (x in 0 until width) {
            val sx = ((x + .5) * image.width / width).toInt().coerceIn(0, image.width - 1)
            pixels[y * width + x] = row[sx]
        }
    }
    return PhotoQuality.review(pixels, width, height)
}
