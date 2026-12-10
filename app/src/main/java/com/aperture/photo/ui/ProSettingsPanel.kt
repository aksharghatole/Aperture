package com.aperture.photo.ui

import android.os.SystemClock
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.ManualExposure
import com.aperture.photo.camera.PreviewSettings
import com.aperture.photo.camera.ProControlState
import com.aperture.photo.camera.ProSettings
import com.aperture.photo.camera.ProShotAdjustment
import com.aperture.photo.camera.ProShotAdvice
import com.aperture.photo.camera.ProVerification
import com.aperture.photo.camera.SettingsCoach
import com.aperture.photo.camera.ShootingMode
import com.aperture.photo.camera.shutterLabel
import kotlin.math.roundToInt

@Composable
internal fun ProSettingsPanel(
    capabilities: CameraCapabilities?, state: ProControlState, sample: PreviewSettings?, mode: ShootingMode,
    enabled: Boolean, manualExposureAllowed: Boolean, lastCapture: ProVerification?,
    submit: (ProSettings) -> Unit,
    shotAdvice: ProShotAdvice = ProShotAdvice(),
    applyShotAdvice: (ProShotAdjustment) -> Unit = {}
) {
    val now = SystemClock.elapsedRealtime()
    val preview = sample?.takeIf { it.fresh(now) }
    val settings = state.settings
    val controlsEnabled = enabled && !state.updating
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Pro settings", style = MaterialTheme.typography.titleSmall)
        Text(capabilities?.proControlSummary() ?: "Checking the active lens…", style = MaterialTheme.typography.bodySmall)
        capabilities?.hardwareSummary()?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        val observed = listOfNotNull(preview?.iso?.let { "ISO $it" }, preview?.shutterLabel())
        if (observed.isNotEmpty()) Text("Live preview · ${observed.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall)
        shotAdvice.lightHint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        shotAdvice.motionHint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        shotAdvice.noiseHint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        shotAdvice.adjustment?.let { adjustment ->
            val value = when (adjustment) {
                is ProShotAdjustment.Manual -> "${shutterLabel(adjustment.exposure.shutterNanos)} · ISO ${adjustment.exposure.iso}"
                is ProShotAdjustment.Compensation -> "${"%+.1f".format(adjustment.ev)} EV"
            }
            TextButton(enabled = controlsEnabled, onClick = { applyShotAdvice(adjustment) }) {
                Text("${adjustment.intent.title} · $value")
            }
        }

        val pro = capabilities?.pro
        pro?.exposure?.let { range ->
            val chosen = settings.exposure
            val metered = SettingsCoach.previewExposure(preview, range, now)
            val advice = SettingsCoach.advise(mode, preview, now)
            Text(advice.shutterTarget, style = MaterialTheme.typography.bodySmall)
            if (chosen == null) {
                Text(advice.isoTip, style = MaterialTheme.typography.bodySmall)
                if (!manualExposureAllowed) {
                    Text("Turn off flash and torch to use manual exposure.", style = MaterialTheme.typography.bodySmall)
                }
                if (metered != null) {
                    TextButton(enabled = controlsEnabled && manualExposureAllowed,
                        onClick = { submit(settings.copy(exposure = metered)) }) {
                        Text("Lock preview ISO and shutter")
                    }
                } else {
                    val fallback = ManualExposure(100.coerceIn(range.iso), 16_666_667L.coerceIn(range.shutterNanos))
                    TextButton(enabled = controlsEnabled && manualExposureAllowed,
                        onClick = { submit(settings.copy(exposure = fallback)) }) {
                        Text("Start with ${shutterLabel(fallback.shutterNanos)} · ISO ${fallback.iso}")
                    }
                }
            } else {
                val isos = (listOf(range.iso.first, chosen.iso, range.iso.last) +
                    listOf(50, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 3200, 6400, 12800))
                    .filter { it in range.iso }.distinct().sorted()
                val times = (listOf(range.shutterNanos.first, chosen.shutterNanos, range.shutterNanos.last) +
                    listOf(8000, 4000, 2000, 1000, 500, 250, 125, 100, 80, 60, 50, 40, 30, 25, 20, 15, 10, 8, 4, 2, 1)
                        .map { 1_000_000_000L / it }).filter { it in range.shutterNanos }.distinct().sorted()
                ProValueSlider("ISO", isos, chosen.iso, controlsEnabled, Int::toString) {
                    submit(settings.copy(exposure = chosen.copy(iso = it)))
                }
                ProValueSlider("Shutter speed", times, chosen.shutterNanos, controlsEnabled, ::shutterLabel) {
                    submit(settings.copy(exposure = chosen.copy(shutterNanos = it)))
                }
                TextButton(enabled = controlsEnabled, onClick = { submit(settings.copy(exposure = null)) }) {
                    Text("Auto exposure")
                }
            }
        }
        pro?.whiteBalance?.takeIf { it.isNotEmpty() }?.let { supported ->
            Text("White balance", style = MaterialTheme.typography.labelLarge)
            Text("Choose the preset that matches the light, or use Auto for mixed lighting.",
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(settings.whiteBalance == null, { submit(settings.copy(whiteBalance = null)) },
                    label = { Text("Auto") }, enabled = controlsEnabled)
                for (preset in supported) FilterChip(settings.whiteBalance == preset,
                    { submit(settings.copy(whiteBalance = preset)) }, label = { Text(preset.title) }, enabled = controlsEnabled)
            }
        }
        pro?.maxFocusDiopters?.let { limit ->
            val focus = settings.focusDiopters
            if (focus == null) {
                TextButton(enabled = controlsEnabled, onClick = {
                    val position = preview?.focusDiopters?.coerceIn(0f, limit) ?: 0f
                    submit(settings.copy(focusDiopters = position))
                }) { Text("Manual focus") }
            } else {
                var draft by remember(focus, limit) { mutableFloatStateOf(focus) }
                val position = if (draft == 0f) "Infinity" else "${(100 * draft / limit).roundToInt()}% toward near"
                Text("Focus · $position", style = MaterialTheme.typography.bodySmall)
                Text("Adjust the focus while checking fine edges on your subject in the preview.",
                    style = MaterialTheme.typography.bodySmall)
                Slider(value = draft, onValueChange = { draft = it }, valueRange = 0f..limit,
                    onValueChangeFinished = { submit(settings.copy(focusDiopters = draft)) }, enabled = controlsEnabled,
                    modifier = Modifier.semantics { contentDescription = "Manual focus distance"; stateDescription = position })
                TextButton(enabled = controlsEnabled, onClick = { submit(settings.copy(focusDiopters = null)) }) {
                    Text("Autofocus")
                }
            }
        }
        if (!settings.isAutomatic) TextButton(enabled = controlsEnabled, onClick = { submit(ProSettings()) }) {
            Text("Restore automatic controls")
        }
        val status = when {
            state.updating -> state.message ?: "Checking the camera’s response…"
            state.message != null -> state.message
            lastCapture == ProVerification.CONFIRMED -> "The last capture reported the selected Pro settings."
            lastCapture == ProVerification.DIFFERENT -> "The camera reported different settings for the last capture. Photo saved."
            lastCapture == ProVerification.UNREPORTED -> "The camera did not report the Pro settings for the last capture. Photo saved."
            !settings.isAutomatic -> "Settings confirmed in the live preview."
            else -> null
        }
        status?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun <T> ProValueSlider(
    title: String, choices: List<T>, selected: T, enabled: Boolean, label: (T) -> String, apply: (T) -> Unit
) {
    var index by remember(choices, selected) { mutableFloatStateOf(choices.indexOf(selected).coerceAtLeast(0).toFloat()) }
    val value = choices[index.roundToInt()]
    Text("$title · ${label(value)}", style = MaterialTheme.typography.bodySmall)
    if (choices.size > 1) Slider(index, { index = it }, valueRange = 0f..choices.lastIndex.toFloat(),
        steps = choices.size - 2, enabled = enabled, onValueChangeFinished = { apply(choices[index.roundToInt()]) },
        modifier = Modifier.semantics { contentDescription = title; stateDescription = label(value) })
}
