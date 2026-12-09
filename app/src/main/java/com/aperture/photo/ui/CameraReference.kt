package com.aperture.photo.ui

import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferenceAppearance
import com.aperture.photo.camera.ReferenceDifference
import com.aperture.photo.imaging.Film
import kotlin.math.roundToInt

internal fun ReferenceAppearance.previewNote(film: Film): String? {
    if (film != Film.CLEAN) return null
    val differences = listOfNotNull(
        when (brightness) {
            ReferenceDifference.LOWER -> "darker"
            ReferenceDifference.HIGHER -> "brighter"
            null -> null
        },
        when (warmColor) {
            ReferenceDifference.LOWER -> "cooler"
            ReferenceDifference.HIGHER -> "warmer"
            null -> null
        }
    )
    return differences.takeIf { it.isNotEmpty() }
        ?.let { "Matched areas in the preview look ${it.joinToString(" and ")} than the reference." }
}

@Composable
internal fun CameraReferenceDialog(
    reference: CameraReferenceState,
    canAlign: Boolean,
    dismiss: () -> Unit,
    chooseFromLibrary: () -> Unit,
    align: () -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(reference::load)
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Reference photo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when {
                    reference.loading -> Text("Loading reference…")
                    reference.error != null -> Text(reference.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    reference.image == null -> Text("Choose a photo to overlay on the viewfinder.")
                }
                TextButton(onClick = chooseFromLibrary, enabled = !reference.loading) {
                    Text("Choose from Aperture Library")
                }
                TextButton(onClick = { picker.launch("image/*") }, enabled = !reference.loading) {
                    Text("Choose from device")
                }
                reference.image?.let { image ->
                    Image(image, "Current reference", Modifier.fillMaxWidth().height(84.dp),
                        contentScale = ContentScale.Fit)
                    val current = reference.alignment
                    ReferenceSlider("Opacity", reference.opacity, 0.1f..0.8f) { reference.opacity = it }
                    ReferenceSlider("Scale", current.scale, ReferenceAlignment.ScaleRange) {
                        val value = reference.alignment
                        reference.alignment = ReferenceAlignment.of(value.x, value.y, it, value.rotationDegrees,
                            value.perspective)
                    }
                    ReferenceSlider("Horizontal position", current.x, ReferenceAlignment.OffsetRange) {
                        val value = reference.alignment
                        reference.alignment = ReferenceAlignment.of(it, value.y, value.scale, value.rotationDegrees,
                            value.perspective)
                    }
                    ReferenceSlider("Vertical position", current.y, ReferenceAlignment.OffsetRange) {
                        val value = reference.alignment
                        reference.alignment = ReferenceAlignment.of(value.x, it, value.scale, value.rotationDegrees,
                            value.perspective)
                    }
                    ReferenceSlider("Rotation", current.rotationDegrees, ReferenceAlignment.RotationRange,
                        valueLabel = "${current.rotationDegrees.roundToInt()}°") {
                        val value = reference.alignment
                        reference.alignment = ReferenceAlignment.of(value.x, value.y, value.scale, it, value.perspective)
                    }
                    TextButton(onClick = align, enabled = canAlign && !reference.loading) {
                        Text("Align in viewfinder")
                    }
                    if (current.perspective != null) {
                        TextButton(onClick = {
                            val value = reference.alignment
                            reference.alignment = ReferenceAlignment.of(value.x, value.y, value.scale, value.rotationDegrees)
                        }) { Text("Remove perspective correction") }
                    }
                    TextButton(onClick = { reference.alignment = ReferenceAlignment.Centered }) {
                        Text("Reset alignment")
                    }
                    TextButton(onClick = {
                        reference.remove()
                        dismiss()
                    }) { Text("Remove reference") }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } }
    )
}

@Composable
internal fun ReferenceAlignmentControls(
    canMatch: Boolean,
    enabled: Boolean,
    matching: Boolean,
    status: String?,
    onMatch: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(status ?: if (matching) "Comparing the viewfinder…" else if (canMatch) {
            "Hold the same scene in view, or drag, pinch, and twist to align."
        } else "Match unavailable. Drag, pinch, and twist to align.",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (canMatch) TextButton(onClick = onMatch, enabled = enabled && !matching) { Text("Match overlay") }
            TextButton(onClick = onReset) { Text("Reset") }
            TextButton(onClick = onDone) { Text("Done") }
        }
    }
}

@Composable
private fun ReferenceSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    valueLabel: String = "${(value * 100).roundToInt()}%", change: (Float) -> Unit
) {
    Text("$label $valueLabel")
    Slider(value = value, onValueChange = change, valueRange = range,
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = valueLabel
        })
}

@Composable
internal fun CameraReferenceOverlay(
    image: ImageBitmap,
    alignment: ReferenceAlignment,
    opacity: Float,
    modifier: Modifier = Modifier
) {
    val painter = remember(image) { BitmapPainter(image) }
    val warp = remember(alignment.perspective) {
        alignment.perspective?.let { perspective ->
            val corners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
            val corrected = FloatArray(corners.size)
            for (index in corners.indices step 2) {
                val x = corners[index] - .5f
                val y = corners[index + 1] - .5f
                val factor = perspective.forwardFactor(x, y)
                corrected[index] = .5f + x * factor
                corrected[index + 1] = .5f + y * factor
            }
            Matrix().takeIf { it.setPolyToPoly(corners, 0, corrected, 0, 4) }
        }
    }
    Canvas(modifier) {
        val bounds = alignment.bounds(image.width, image.height, size.width, size.height)
        val center = Offset(bounds.left + bounds.width / 2f, bounds.top + bounds.height / 2f)
        rotate(alignment.rotationDegrees, center) {
            translate(bounds.left, bounds.top) {
                val overlaySize = Size(bounds.width, bounds.height)
                if (warp == null || bounds.width <= 0f || bounds.height <= 0f) {
                    with(painter) { draw(overlaySize, alpha = opacity) }
                } else drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val checkpoint = native.save()
                    try {
                        native.scale(bounds.width, bounds.height)
                        native.concat(warp)
                        native.scale(1f / bounds.width, 1f / bounds.height)
                        with(painter) { draw(overlaySize, alpha = opacity) }
                    } finally {
                        native.restoreToCount(checkpoint)
                    }
                }
            }
        }
    }
}
