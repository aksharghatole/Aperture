package com.aperture.photo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.aperture.photo.imaging.BestShot
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.imaging.ShotEvidence
import com.aperture.photo.imaging.samplePhotoReview
import com.aperture.photo.library.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ComparedShot(val preview: Bitmap, val evidence: ShotEvidence?)

private fun loadComparison(photo: Photo): ComparedShot {
    val decoded = PhotoRenderer.decode(photo.file, 480)
    val preview = try {
        val scale = minOf(1.0, 480.0 / maxOf(decoded.width, decoded.height))
        Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1), true)
    } catch (failure: Exception) {
        decoded.recycle()
        throw failure
    }
    if (preview !== decoded) decoded.recycle()
    val review = samplePhotoReview(preview)
    val side = BestShot.GridSide
    val pattern = Bitmap.createScaledBitmap(preview, side, side, true)
    val values = IntArray(side * side)
    try {
        pattern.getPixels(values, 0, side, 0, 0, side, side)
    } finally {
        if (pattern !== preview) pattern.recycle()
    }
    val evidence = if (review == null || values.any { it ushr 24 != 255 }) null else {
        val grid = values.map { pixel ->
            (54 * (pixel ushr 16 and 255) + 183 * (pixel ushr 8 and 255) + 19 * (pixel and 255) + 128) / 256
        }
        ShotEvidence(preview.width.toDouble() / preview.height, grid, review)
    }
    return ComparedShot(preview, evidence)
}

@Composable
internal fun BestShotDialog(photos: List<Photo>, dismiss: () -> Unit, open: (Photo) -> Unit) {
    var results by remember(photos) { mutableStateOf<List<ComparedShot?>?>(null) }
    LaunchedEffect(photos) {
        results = withContext(Dispatchers.IO) {
            photos.take(BestShot.MaxPhotos).map { photo ->
                try { loadComparison(photo) } catch (_: java.io.IOException) { null }
                catch (_: RuntimeException) { null }
            }
        }
    }
    val data = results
    val preferred = data?.let { BestShot.recommend(it.map { shot -> shot?.evidence }) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Compare shots") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Compare original photo previews, without film looks or saved edits. Select similar views for a meaningful comparison.")
            when {
                data == null -> Text("Checking ${photos.size} photos…")
                preferred != null -> Text("Photo ${preferred + 1} has fewer near-black and near-white pixels in these comparable samples.",
                    style = MaterialTheme.typography.titleSmall)
                else -> Text("No clear tonal preference. Photos may be too different, too close, or unreadable.")
            }
            data?.forEachIndexed { index, shot ->
                HorizontalDivider()
                Text("Photo ${index + 1}" + if (index == preferred) " · Tonal candidate" else "",
                    style = MaterialTheme.typography.titleSmall)
                if (shot == null) Text("Preview unavailable")
                else {
                    Image(remember(shot.preview) { shot.preview.asImageBitmap() },
                        "Original photo ${index + 1}", Modifier.fillMaxWidth().heightIn(max = 180.dp),
                        contentScale = ContentScale.Fit)
                    val metrics = shot.evidence?.review
                    if (metrics == null) Text("Insufficient opaque sample evidence.")
                    else {
                        Text("Near black: ${metrics.nearBlackPercent}% · Near white: ${metrics.nearWhitePercent}%")
                        Text("Bright color channels: ${metrics.channelClippingPercent}%")
                        metrics.detailPercent?.let { Text("Strong sampled transitions: $it%") }
                    }
                    TextButton(onClick = { open(photos[index]) }) { Text("Open photo ${index + 1}") }
                }
            }
            Text("Tonal preference is not a sharpness or artistic-quality ranking. Lighting, expression, focus and framing still need visual inspection. Nothing is deleted or changed.",
                style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
}
