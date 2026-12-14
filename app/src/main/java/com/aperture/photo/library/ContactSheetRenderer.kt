package com.aperture.photo.library

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

internal object ContactSheetRenderer {
    fun render(roll: VirtualFilmRoll, preview: (String) -> Bitmap?): Bitmap {
        val cell = 480
        val pitch = 504
        val header = 96
        val rowHeight = 528
        val output = Bitmap.createBitmap(3 * pitch + 24, header + (roll.capacity / 3) * rowHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(output)
            canvas.drawColor(Color.rgb(24, 24, 24))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                color = Color.WHITE
                textSize = 32f
            }
            canvas.save()
            canvas.clipRect(24, 0, output.width - 24, header)
            canvas.drawText(roll.name, 24f, 38f, paint)
            paint.textSize = 24f
            canvas.drawText("${roll.film.title} · ${roll.photoIds.size}/${roll.capacity} exposed", 24f, 72f, paint)
            canvas.restore()
            for (index in 0 until roll.capacity) {
                val x = 24f + index % 3 * pitch
                val y = header.toFloat() + index / 3 * rowHeight
                val id = roll.photoIds.getOrNull(index)
                val image = id?.let(preview)
                if (image != null) {
                    try {
                        val scale = minOf(cell.toFloat() / image.width, cell.toFloat() / image.height)
                        val w = image.width * scale
                        val h = image.height * scale
                        val left = x + (cell - w) / 2
                        val top = y + (cell - h) / 2
                        canvas.drawBitmap(image, null, RectF(left, top, left + w, top + h), paint)
                    } finally { image.recycle() }
                } else {
                    canvas.drawText(if (id == null) "Unused" else "Missing", x + 24, y + cell / 2, paint)
                }
                canvas.drawText((index + 1).toString().padStart(2, '0'), x, y + cell + 30, paint)
            }
            return output
        } catch (failure: Throwable) {
            output.recycle()
            throw failure
        }
    }
}
