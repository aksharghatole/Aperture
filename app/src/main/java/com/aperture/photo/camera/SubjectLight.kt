package com.aperture.photo.camera

import kotlin.math.abs

/** Local eye-area brightness proxy; not face segmentation or a light-source estimate. */
data class SubjectLight(val localMean: Float, val surroundingMean: Float) {
    val possibleBacklight: Boolean
        get() = localMean in 8f..90f && surroundingMean - localMean >= 65f

    companion object {

        /** Measures the estimated group region against a surrounding ring; not face segmentation. */
        fun measure(samples: IntArray, width: Int, height: Int, group: PortraitGroup): SubjectLight? {
            if (width < 8 || height < 8 || width.toLong() * height != samples.size.toLong()) return null
            val bounds = listOf(group.left, group.top, group.right, group.bottom)
            if (bounds.any { !it.isFinite() } || group.left !in 0f..1f ||
                group.top !in 0f..1f || group.right !in 0f..1f || group.bottom !in 0f..1f ||
                group.left >= group.right || group.top >= group.bottom) return null
            var local = 0L
            var outside = 0L
            var count = 0
            var other = 0
            val padX = ((group.right - group.left) * .12f).coerceAtLeast(.04f)
            val padY = ((group.bottom - group.top) * .12f).coerceAtLeast(.04f)
            for (y in 0 until height) for (x in 0 until width) {
                val value = samples[y * width + x]
                if (value !in 0..255) return null
                val nx = (x + .5f) / width
                val ny = (y + .5f) / height
                if (nx in group.left..group.right && ny in group.top..group.bottom) {
                    local += value
                    count++
                } else if (nx < group.left - padX || nx > group.right + padX ||
                    ny < group.top - padY || ny > group.bottom + padY) {
                    outside += value
                    other++
                }
            }
            if (count < 4 || other < 4) return null
            return SubjectLight(local.toFloat() / count, outside.toFloat() / other)
        }

        fun measure(samples: IntArray, width: Int, height: Int, anchor: FocusRegion): SubjectLight? {
            if (width < 8 || height < 8 || width.toLong() * height != samples.size.toLong()) return null
            if (anchor.x !in .15f.. .85f || anchor.y !in .15f.. .85f) return null
            var local = 0L
            var outside = 0L
            var count = 0
            var other = 0
            for (y in 0 until height) for (x in 0 until width) {
                val value = samples[y * width + x]
                if (value !in 0..255) return null
                val dx = abs((x + .5f) / width - anchor.x)
                val dy = abs((y + .5f) / height - anchor.y)
                if (dx <= .12f && dy <= .12f) {
                    local += value
                    count++
                } else if (dx >= .22f || dy >= .22f) {
                    outside += value
                    other++
                }
            }
            if (count < 4 || other < 4) return null
            return SubjectLight(local.toFloat() / count, outside.toFloat() / other)
        }
    }
}
