package com.aperture.photo.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferenceColorRange
import com.aperture.photo.camera.ReferenceRaster
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.library.Photo
import com.aperture.photo.library.PhotoLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Holds one downsampled reference for the lifetime of the activity's camera session. */
internal class CameraReferenceState(application: Application) : AndroidViewModel(application) {
    var image by mutableStateOf<ImageBitmap?>(null)
        private set
    var matchImage by mutableStateOf<ReferenceRaster?>(null)
        private set
    var opacity by mutableFloatStateOf(.35f)
    var alignment by mutableStateOf(ReferenceAlignment.Centered)
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var decodeJob: Job? = null

    fun load(uri: Uri) = load {
        val source = ImageDecoder.createSource(getApplication<Application>().contentResolver, uri)
        PhotoRenderer.decode(source, maxEdge = 1280)
    }

    fun loadLibraryPhoto(photo: Photo, library: PhotoLibrary) = load {
        library.renderSavedPreview(photo, maxEdge = 1280)
    }

    private fun load(decode: () -> Bitmap) {
        if (loading) return
        loading = true
        error = null
        decodeJob = viewModelScope.launch {
            try {
                val (overlay, raster) = withContext(Dispatchers.IO) {
                    val decoded = decode()
                    decoded.asImageBitmap() to decoded.toReferenceRaster()
                }
                image = overlay
                matchImage = raster
                alignment = ReferenceAlignment.Centered
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Could not open that reference. Choose another image."
            } catch (_: OutOfMemoryError) {
                error = "Not enough memory for that reference. Choose a smaller image."
            } finally {
                loading = false
            }
        }
    }

    fun remove() {
        decodeJob?.cancel()
        image = null
        matchImage = null
        alignment = ReferenceAlignment.Centered
        opacity = .35f
        error = null
    }

    private fun Bitmap.toReferenceRaster(): ReferenceRaster? {
        val scale = (ReferenceRaster.MaxEdge.toFloat() / maxOf(width, height)).coerceAtMost(1f)
        val w = (width * scale).roundToInt().coerceAtLeast(1)
        val h = (height * scale).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(this, w, h, true)
        val pixels = IntArray(w * h)
        try {
            small.getPixels(pixels, 0, w, 0, 0, w, h)
        } finally {
            if (small !== this) small.recycle()
        }
        val colors = IntArray(pixels.size)
        val alternateLuma = IntArray(pixels.size)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            if (pixel ushr 24 != 255) return null
            val red = pixel ushr 16 and 255
            val green = pixel ushr 8 and 255
            val blue = pixel and 255
            colors[index] = ReferenceColorRange.rgb(red, blue)
            alternateLuma[index] = (77 * red + 150 * green + 29 * blue + 128) shr 8
            pixels[index] = (54 * red + 183 * green + 19 * blue + 128) shr 8
        }
        return ReferenceRaster(w, h, pixels, width.toFloat() / height, colors, alternateLuma)
    }
}
