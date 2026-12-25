package com.aperture.photo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aperture.photo.imaging.PhotoReview
import com.aperture.photo.imaging.samplePhotoReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PhotoReviewDialog(image: Bitmap, label: String, dismiss: () -> Unit) {
    var result by remember(image) { mutableStateOf<Result<PhotoReview?>?>(null) }
    LaunchedEffect(image) {
        result = withContext(Dispatchers.Default) {
            runCatching {
                samplePhotoReview(image)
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
                        val coaching = com.aperture.photo.imaging.PhotoCoaching.suggestions(data)
                        if (coaching.isNotEmpty()) {
                            Text("Optional next-shot ideas", style = MaterialTheme.typography.titleSmall)
                            coaching.forEach { tip ->
                                Text(tip.title, style = MaterialTheme.typography.titleSmall)
                                Text(tip.evidence, style = MaterialTheme.typography.bodySmall)
                                Text(tip.whyItMayMatter)
                                Text("Try next: ${tip.nextShot}")
                            }
                        }
                        Text("${data.sampleCount} opaque sampled pixels. Preview estimates only; not a RAW clipping, noise or blur measurement. Intentional lighting and artistic choices may be appropriate.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
}
