package com.aperture.photo.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.CameraSession
import com.aperture.photo.camera.DiagnosticJpeg
import com.aperture.photo.camera.FocusStatus
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CheckStatus(val label: String) {
    NOT_RUN("Not run"), RUNNING("Checking"), PASSED("Passed"), FAILED("Failed"),
    UNAVAILABLE("Unavailable"), INTERRUPTED("Interrupted")
}

private data class Check(val status: CheckStatus, val detail: String? = null) {
    fun summary() = listOfNotNull(status.label, detail).joinToString(" · ")
}

private val NotRun = Check(CheckStatus.NOT_RUN)
private val Running = Check(CheckStatus.RUNNING)
private val Passed = Check(CheckStatus.PASSED)
private val Interrupted = Check(CheckStatus.INTERRUPTED, "Camera paused. Run the check again.")
private val FocusUnavailable = Check(CheckStatus.UNAVAILABLE, "The active camera does not report support for center autofocus.")
private val CheckLabels = listOf("Live preview", "Scene analysis", "Center autofocus", "JPEG capture")

private class CameraCheckRun {
    var session by mutableStateOf<CameraSession?>(null)
    var ready by mutableStateOf(false)
    var canFlip by mutableStateOf(false)
    var lens by mutableStateOf("Unknown")
    var capabilities by mutableStateOf<CameraCapabilities?>(null)
    var hdrReported by mutableStateOf(false)
    var preview by mutableStateOf(Running)
    var analysis by mutableStateOf(NotRun)
    var focus by mutableStateOf(NotRun)
    var capture by mutableStateOf(NotRun)
    var captureFile by mutableStateOf<File?>(null)
    val busy get() = focus == Running || capture == Running

    fun switchCamera() {
        val active = session ?: return
        lens = "Unknown"
        hdrReported = false
        preview = Running
        analysis = NotRun
        focus = NotRun
        capture = NotRun
        active.flip()
    }

    fun results(): List<Pair<String, Check>> {
        val focusResult = if (focus == NotRun && capabilities?.autofocusMetering == false) FocusUnavailable else focus
        return CheckLabels.zip(listOf(preview, analysis, focusResult, capture))
    }
}

@Composable
internal fun DiagnosticsScreen(back: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember(context) { mutableStateOf(cameraPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf<CameraCheckRun?>(null) }
    var reportMessage by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        denied = !allowed
        if (allowed) run = CameraCheckRun()
    }
    DisposableEffect(context, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = cameraPermission(context)
            if (event == Lifecycle.Event.ON_PAUSE) run?.let { active ->
                if (active.focus == Running) active.focus = Interrupted
                if (active.capture == Running) active.capture = Interrupted
                active.captureFile = null
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val active = run?.takeIf { granted }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("Camera diagnostics", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = back) { Text("Back") }
        }
        Text("Point at a well-lit subject with visible detail. Run the camera check, then try focus and a test photo.")
        if (denied && !granted) {
            Text("Camera permission was denied. If Android no longer asks, allow it in Settings.",
                color = MaterialTheme.colorScheme.error)
        }
        Button(enabled = active?.busy != true, onClick = {
            if (cameraPermission(context)) {
                granted = true
                run = CameraCheckRun()
            } else permission.launch(Manifest.permission.CAMERA)
        }) { Text(if (active == null) "Start camera check" else "Restart camera check") }

        if (active != null) key(active) {
            DiagnosticsPreview(active)
            Text("Lens: ${active.lens}")
            OutlinedButton(enabled = active.ready && !active.busy && active.capabilities?.autofocusMetering == true,
                onClick = {
                    active.focus = Running
                    active.session?.focus(.5f, .5f)
                }) { Text("Test center autofocus") }
            Button(enabled = active.ready && !active.busy, onClick = {
                val connection = active.session ?: return@Button
                val file = runCatching { File.createTempFile("aperture-diagnostic-", ".jpg", context.cacheDir) }
                    .getOrNull()
                if (file == null) {
                    active.capture = Check(CheckStatus.FAILED, "Could not create a temporary file.")
                    return@Button
                }
                active.captureFile = file
                active.capture = Running
                connection.takePhoto(file) { saved ->
                    if (active.captureFile !== file) file.delete()
                    else scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        val jpeg = try {
                            if (saved) withContext(Dispatchers.IO) {
                                runCatching { DiagnosticJpeg.read(file) }.getOrNull()
                            } else null
                        } finally {
                            file.delete()
                        }
                        if (active.captureFile === file) {
                            active.capture = when {
                                jpeg != null -> Check(CheckStatus.PASSED, "Decoded JPEG, ${jpeg.width} × ${jpeg.height}")
                                saved -> Check(CheckStatus.FAILED, "Saved file could not be decoded as JPEG.")
                                else -> Check(CheckStatus.FAILED, "CameraX could not save the test photo.")
                            }
                            active.captureFile = null
                        }
                    }
                }
            }) { Text("Take test photo") }
        }

        val results = active?.results().orEmpty()
        if (results.isNotEmpty()) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((label, check) in results) Text("$label: ${check.summary()}")
            }
        }
        Text("The report contains device details and check results. The test photo is discarded after the check.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = {
            val report = diagnosticsReport(context, granted, active)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, report)
            }
            reportMessage = if (runCatching {
                context.startActivity(Intent.createChooser(send, "Aperture diagnostics"))
            }.isFailure) "Android could not open the share sheet." else null
        }) { Text("Share text report") }
        TextButton(onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            reportMessage = if (clipboard != null && runCatching {
                clipboard.setPrimaryClip(ClipData.newPlainText("Aperture diagnostics", diagnosticsReport(context, granted, active)))
            }.isSuccess) "Report copied. Paste it into your chat." else "Android could not copy the report."
        }) { Text("Copy report") }
        reportMessage?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (active?.canFlip == true) {
            TextButton(enabled = active.ready && !active.busy, onClick = active::switchCamera) {
                Text("Switch camera and start new checks")
            }
        }
    }
}

@Composable
private fun DiagnosticsPreview(run: CameraCheckRun) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surface)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (!run.ready) Text(run.preview.summary(), Modifier.align(Alignment.Center).padding(12.dp))
    }
    DisposableEffect(view, owner) {
        val session = CameraSession(view, owner,
            onScene = { scene -> if (scene != null && run.ready) run.analysis = Passed },
            onReady = { streaming, flip, hasAnalysis ->
                run.ready = streaming
                run.canFlip = flip
                if (streaming) {
                    run.lens = when (run.session?.activeLensFacing) {
                        CameraSelector.LENS_FACING_FRONT -> "Front"
                        CameraSelector.LENS_FACING_BACK -> "Rear"
                        else -> "Unknown"
                    }
                    run.preview = Passed
                    if (!hasAnalysis) run.analysis = Check(CheckStatus.UNAVAILABLE, "Preview and capture only.")
                    else if (run.analysis == NotRun) run.analysis = Running
                }
            },
            onZoom = {}, onExposure = {}, onFlash = {},
            onFocus = { result -> if (run.focus == Running) {
                run.focus = when (result?.status) {
                    FocusStatus.PENDING -> Running
                    FocusStatus.SUCCESS -> Passed
                    FocusStatus.FAILED -> Check(CheckStatus.FAILED, "CameraX did not confirm a focus lock.")
                    null -> Interrupted
                    else -> Check(CheckStatus.UNAVAILABLE, "CameraX could not use autofocus at the preview center.")
                }
            } },
            onError = { run.preview = Check(CheckStatus.FAILED, it) },
            onCapabilities = { run.capabilities = it },
            onHdrState = { run.hdrReported = it.available })
        run.session = session
        onDispose {
            run.captureFile = null
            run.session = null
            session.close()
        }
    }
    LaunchedEffect(run.preview) {
        if (run.preview == Running) {
            delay(10_000)
            if (run.preview == Running) run.preview = Check(CheckStatus.FAILED, "Preview did not start within 10 seconds.")
        }
    }
    LaunchedEffect(run.ready, run.analysis) {
        if (run.ready && run.analysis == Running) {
            delay(5_000)
            if (run.ready && run.analysis == Running) {
                run.analysis = Check(CheckStatus.FAILED, "No usable scene reading within 5 seconds.")
            }
        }
    }
    LaunchedEffect(run.focus) {
        if (run.focus == Running) {
            delay(6_000)
            if (run.focus == Running) run.focus = Check(CheckStatus.FAILED, "No autofocus result within 6 seconds.")
        }
    }
    val captureFile = run.captureFile
    LaunchedEffect(captureFile) {
        if (captureFile != null) {
            delay(15_000)
            if (run.captureFile === captureFile) {
                run.captureFile = null
                run.capture = Check(CheckStatus.FAILED, "No verified JPEG within 15 seconds.")
            }
        }
    }
}

private fun diagnosticsReport(context: Context, granted: Boolean, run: CameraCheckRun?): String {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown"
    val sensors = context.getSystemService(SensorManager::class.java)
    fun sensor(name: Int) = if (sensors?.getDefaultSensor(name) != null) "Present" else "Not reported"
    fun reported(value: Boolean?) = when (value) {
        true -> "Reported"
        false -> "Not reported"
        null -> "Unknown"
    }
    return buildString {
        appendLine("Aperture $version camera diagnostics")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Camera permission: ${if (granted) "Granted" else "Not granted"}")
        appendLine("Lens: ${run?.lens ?: "Unknown"}")
        for ((label, check) in run?.results().orEmpty().ifEmpty { CheckLabels.map { it to NotRun } }) {
            appendLine("$label: ${check.summary()}")
        }
        appendLine("HDR extension availability: ${reported(run?.hdrReported?.takeIf { run.capabilities != null })}")
        appendLine("Exposure compensation support: ${reported(run?.capabilities?.exposureCompensation)}")
        appendLine("Flash support: ${reported(run?.capabilities?.flash)}")
        appendLine("Zoom support: ${reported(run?.capabilities?.zoom)}")
        appendLine("Pro ISO and shutter controls: ${reported(run?.capabilities?.pro?.let { it.exposure != null })}")
        appendLine("Pro focus distance control: ${reported(run?.capabilities?.pro?.let { it.maxFocusDiopters != null })}")
        appendLine("Pro white-balance presets: ${run?.capabilities?.pro?.whiteBalance?.map { it.title }
            ?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None reported"}")
        appendLine("Gyroscope: ${sensor(Sensor.TYPE_GYROSCOPE)}")
        append("Linear acceleration sensor: ${sensor(Sensor.TYPE_LINEAR_ACCELERATION)}")
    }
}
