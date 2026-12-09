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
import com.aperture.photo.imaging.AutoEnhance
import com.aperture.photo.imaging.EnhancePlan
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.imaging.samplePhotoReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class EnhancementInput(val source: Bitmap, val before: Bitmap, val plan: EnhancePlan)

@Composable
internal fun AutoEnhanceDialog(source: Bitmap, base: Recipe, dismiss: () -> Unit, apply: (Recipe) -> Unit) {
    var input by remember(source, base) { mutableStateOf<Result<EnhancementInput>?>(null) }
    var strength by remember(source, base) { mutableFloatStateOf(.75f) }
    var before by remember { mutableStateOf(false) }
    LaunchedEffect(source, base) {
        input = withContext(Dispatchers.Default) {
            runCatching {
                val scale = minOf(1.0, 640.0 / maxOf(source.width, source.height))
                val small = Bitmap.createScaledBitmap(source,
                    (source.width * scale).roundToInt().coerceAtLeast(1),
                    (source.height * scale).roundToInt().coerceAtLeast(1), true)
                val baseline = PhotoRenderer.render(small, base)
                EnhancementInput(small, baseline,
                    AutoEnhance.propose(samplePhotoReview(baseline), samplePhotoReview(small)))
            }
        }
    }
    val data = input?.getOrNull()
    val candidate = data?.plan?.apply(base, strength)
    var result by remember(data, candidate) { mutableStateOf<Result<Bitmap>?>(null) }
    LaunchedEffect(data, candidate) {
        if (data != null && candidate != null) {
            result = withContext(Dispatchers.Default) {
                runCatching { if (candidate == base) data.before else PhotoRenderer.render(data.source, candidate) }
            }
        }
    }
    val image = if (before) data?.before else result?.getOrNull()
    AlertDialog(onDismissRequest = dismiss, title = { Text("Auto enhance") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    input == null -> Text("Analysing your current edit…")
                    data == null || result?.isFailure == true -> Text("Could not prepare an enhancement. Your edit is unchanged.")
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = before, onClick = { before = true }, label = { Text("Before") })
                            FilterChip(selected = !before, onClick = { before = false }, label = { Text("After") })
                        }
                        if (image != null) Image(remember(image) { image.asImageBitmap() },
                            if (before) "Current edit" else "Proposed enhancement",
                            Modifier.fillMaxWidth().heightIn(max = 220.dp), contentScale = ContentScale.Fit)
                        else Text("Updating preview…")
                        Text("Strength ${(strength * 100).roundToInt()}%")
                        LabeledEditSlider("Enhancement strength", strength, 0f..1f,
                            { strength = it; before = false }, onFinished = {})
                        if (candidate == base) Text("No tonal adjustment at this strength.")
                        else if (candidate != null) {
                            Text("Proposed changes", style = MaterialTheme.typography.titleSmall)
                            if (candidate.exposure != base.exposure) Text("Exposure ${"%+.2f".format(candidate.exposure - base.exposure)} EV")
                            if (candidate.contrast != base.contrast) Text("Contrast adjusted")
                            if (candidate.shadows != base.shadows) Text("Shadows lifted")
                            if (candidate.highlights != base.highlights) Text("Highlights reduced")
                            if (candidate.warmth != base.warmth) Text("Warmth corrected from possible neutral pixels")
                            if (candidate.tint != base.tint) Text("Tint corrected from possible neutral pixels")
                        }
                        Text("Small tonal suggestions use the current edit. Optional warmth and tint estimates use distributed low-chroma pixels from the source; intentional color casts can make them wrong and they are omitted for non-Clean film recipes. Compare before and after. No missing source detail can be recovered. Film, crop and other edits stay intact.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = candidate != null && candidate != base && result?.isSuccess == true,
                onClick = { candidate?.let(apply) }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
