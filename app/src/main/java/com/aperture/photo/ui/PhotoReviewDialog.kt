package com.aperture.photo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aperture.photo.imaging.PhotoQuality
import com.aperture.photo.imaging.PhotoReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun PhotoReviewDialog(image: Bitmap, label: String, dismiss: () -> Unit) {
    var result by remember(image) { mutableStateOf<Result<PhotoReview?>?>(null) }
    LaunchedEffect(image) {
        result = withContext(Dispatchers.Default) {
            runCatching {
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
                PhotoQuality.review(pixels, width, height)
            }
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Photo review") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                val data = result?.getOrNull()
                when {
                    result == null -> Text("Checking preview…")
                    data == null -> Text("Not enough visible preview detail to review, or the preview could not be read.")
                    else -> {
                        Text("Near black: ${data.nearBlackPercent}% · Near white: ${data.nearWhitePercent}%")
                        Text("At least one bright color channel: ${data.channelClippingPercent}%")
                        Text("Tonal span (5th–95th percentile): ${data.tonalSpan} / 255")
                        data.detailPercent?.let { Text("Strong sampled transitions: $it%") }
                        Text("Observations", style = MaterialTheme.typography.titleSmall)
                        data.findings.forEach { Text(it) }
                        Text("${data.sampleCount} opaque sampled pixels. Preview estimates only; not a RAW clipping, noise or blur measurement. Intentional lighting and artistic choices may be appropriate.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
}
