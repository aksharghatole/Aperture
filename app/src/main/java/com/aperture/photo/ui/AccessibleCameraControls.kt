package com.aperture.photo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.photo.camera.CompositionCue

/** Keep all three actions in equal-width cells, not three fixed-size boxes. */
@Composable
internal fun CameraShutterBar(
    ready: Boolean,
    busy: Boolean,
    shutterEnabled: Boolean,
    steadyArmed: Boolean,
    countdown: Int?,
    canFlip: Boolean,
    flipEnabled: Boolean,
    onOpenLibrary: () -> Unit,
    onShutter: () -> Unit,
    onFlip: () -> Unit,
    thumbnail: (@Composable () -> Unit)? = null,
    steadyCountdown: Boolean = false
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val panelWidth = maxWidth
        val shutterSize = (panelWidth / 3).coerceAtMost(66.dp).coerceAtLeast(48.dp)
        val shutterColor = MaterialTheme.colorScheme.primary.copy(alpha = if (ready) 1f else .36f)
        val description = when {
            steadyArmed -> "Cancel auto capture"
            countdown != null -> "Cancel timer"
            else -> "Shutter"
        }
        val gallery: @Composable () -> Unit = {
            if (thumbnail != null) {
                Box(Modifier.size(49.dp).clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "Open library" }
                    .clickable(enabled = !busy, role = Role.Button, onClickLabel = "Open library", onClick = onOpenLibrary)) {
                    thumbnail()
                }
            } else {
                TextButton(enabled = !busy, onClick = onOpenLibrary,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Photos", fontSize = 11.sp) }
            }
        }
        val shutter: @Composable () -> Unit = {
            Box(Modifier.size(shutterSize).border(1.dp, shutterColor, CircleShape).clip(CircleShape)
                .semantics {
                    contentDescription = description
                    stateDescription = when {
                        busy -> "Taking photo"
                        steadyArmed && steadyCountdown -> "1 second remaining"
                        steadyArmed -> "Armed"
                        countdown != null -> "$countdown seconds remaining"
                        ready -> "Ready"
                        else -> "Not ready"
                    }
                }
                .clickable(enabled = shutterEnabled, role = Role.Button,
                    onClickLabel = if (description == "Shutter") "Take photo" else description,
                    onClick = onShutter), contentAlignment = Alignment.Center) {
                when {
                    busy -> CircularProgressIndicator(Modifier.size(29.dp), strokeWidth = 2.dp)
                    steadyArmed -> Text("Stop", color = Color.White, fontSize = 11.sp)
                    countdown != null -> Text("$countdown", color = Color.White, fontWeight = FontWeight.SemiBold)
                    else -> Box(Modifier.size((shutterSize - 13.dp).coerceAtLeast(35.dp)).background(shutterColor, CircleShape))
                }
            }
        }
        val flip: @Composable () -> Unit = {
            if (canFlip) TextButton(enabled = flipEnabled, onClick = onFlip,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Flip", fontSize = 11.sp) }
        }
        if (panelWidth >= 144.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).heightIn(min = 66.dp), contentAlignment = Alignment.Center) { gallery() }
                Box(Modifier.weight(1f).heightIn(min = 66.dp), contentAlignment = Alignment.Center) { shutter() }
                Box(Modifier.weight(1f).heightIn(min = 66.dp), contentAlignment = Alignment.Center) { flip() }
            }
        } else {
            // Extremely narrow multi-window panels cannot fit three 48dp controls side by side.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                shutter()
                if (panelWidth >= 96.dp) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { gallery() }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { flip() }
                } else {
                    gallery()
                    flip()
                }
            }
        }
    }
}

/** Visual advice can refresh every frame; expose only stable cues to a screen reader. */
@Composable
internal fun CameraFramingHint(
    text: String,
    screenReaderActive: Boolean,
    announcedCue: CompositionCue?,
    announceStatus: Boolean,
    modifier: Modifier = Modifier
) {
    val accessibility = when {
        announceStatus -> Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        screenReaderActive -> Modifier.clearAndSetSemantics {
            contentDescription = announcedCue?.words ?: "No stable framing cue. Use the shooting coach for guidance."
            if (announcedCue != null) liveRegion = LiveRegionMode.Polite
        }
        else -> Modifier
    }
    Text(text, color = Color.White, fontSize = 13.sp, modifier = modifier.then(accessibility))
}
