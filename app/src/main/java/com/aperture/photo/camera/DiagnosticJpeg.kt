package com.aperture.photo.camera

import android.graphics.BitmapFactory
import java.io.File

internal data class DiagnosticJpeg(val width: Int, val height: Int) {
    companion object {
        fun read(file: File): DiagnosticJpeg? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outMimeType != "image/jpeg" || bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 256) {
                    inSampleSize *= 2
                }
            }) ?: return null
            decoded.recycle()
            return DiagnosticJpeg(bounds.outWidth, bounds.outHeight)
        }
    }
}
