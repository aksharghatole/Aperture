package com.aperture.photo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aperture.photo.camera.CameraSession
import com.aperture.photo.camera.CameraZoom
import com.aperture.photo.camera.CameraFlashMode
import com.aperture.photo.camera.CameraFlashState
import com.aperture.photo.camera.CameraOperatingMode
import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.HdrState
import com.aperture.photo.camera.CameraControlPolicy
import com.aperture.photo.camera.ExposureRequestSource
import com.aperture.photo.camera.CreativeIntention
import com.aperture.photo.camera.CreativeIntentionEvidenceTracker
import com.aperture.photo.camera.CreativeIntentionPolicy
import com.aperture.photo.camera.ExposureCompensation
import com.aperture.photo.camera.ExposureAssistMode
import com.aperture.photo.camera.ExposureSuggestion
import com.aperture.photo.camera.ExposureStability
import com.aperture.photo.camera.SmartExposure
import com.aperture.photo.camera.ShootingCoach
import com.aperture.photo.camera.SceneModeTracker
import com.aperture.photo.camera.PreviewSettings
import com.aperture.photo.camera.ProControlState
import com.aperture.photo.camera.ProShotAdjustment
import com.aperture.photo.camera.ProShotAdvice
import com.aperture.photo.camera.LivePhotographyAdvisor
import com.aperture.photo.camera.SubjectMotionTracker
import com.aperture.photo.camera.SubjectMotionEvidence
import com.aperture.photo.camera.ProShotCoach
import com.aperture.photo.camera.ProVerification
import com.aperture.photo.camera.SettingsCoach
import com.aperture.photo.camera.SceneModeSuggestion
import com.aperture.photo.camera.Steadiness
import com.aperture.photo.camera.SteadyShutter
import com.aperture.photo.camera.SteadyShutterStep
import com.aperture.photo.camera.FramingStabilityTracker
import com.aperture.photo.camera.FocusStatus
import com.aperture.photo.camera.FocusFeedback
import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferenceMatch
import com.aperture.photo.camera.ReferenceMatcher
import com.aperture.photo.camera.SelfTimer
import com.aperture.photo.camera.SelfTimerCountdown
import com.aperture.photo.camera.SelfTimerStep
import com.aperture.photo.camera.Composition
import com.aperture.photo.camera.CompositionAnchor
import com.aperture.photo.camera.CompositionGuide
import com.aperture.photo.camera.CompositionGuideGeometry
import com.aperture.photo.camera.Framing
import com.aperture.photo.camera.ManualSubject
import com.aperture.photo.camera.Scene
import com.aperture.photo.camera.SceneReading
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.aperture.photo.camera.ShootingMode
import com.aperture.photo.camera.IntentionCameraCapabilities
import com.aperture.photo.camera.VolumeShutterPolicy
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.Photo
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class PendingShutter(
    val countdown: SelfTimerCountdown,
    val film: Film,
    val session: CameraSession,
    val autoEdit: Boolean
)

private data class SteadyShot(
    val armedAt: Long, val session: CameraSession, val film: Film, val mode: ShootingMode,
    val zoom: Float, val exposureIndex: Int?, val flash: CameraFlashMode?, val timer: Int,
    val focusRequestId: Int, val anchor: CompositionAnchor, val autoEdit: Boolean
)

@Composable
internal fun CameraScreen(
    operations: PhotoOperations,
    reference: CameraReferenceState,
    latest: Photo?,
    onVolumeShutterChanged: (((() -> Boolean)?) -> Unit),
    openLibrary: () -> Unit,
    openReferenceLibrary: () -> Unit,
    openDiagnostics: () -> Unit,
    onReviewCapture: (Photo, Boolean) -> Unit = { _, _ -> }
) {
    val library = operations.library
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    var moreMenuOpen by remember { mutableStateOf(false) }
    var rollDialogOpen by rememberSaveable { mutableStateOf(false) }
    var rollName by rememberSaveable { mutableStateOf("") }
    var rollCapacity by rememberSaveable { mutableIntStateOf(36) }
    var granted by remember { mutableStateOf(cameraPermission(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val cameraPreferences = remember(context) { context.getSharedPreferences("camera", Context.MODE_PRIVATE) }
    var creativeIntention by remember(cameraPreferences) {
        mutableStateOf(CreativeIntention.fromPreference(
            cameraPreferences.getString(CreativeIntention.PreferenceKey, null)))
    }
    var film by rememberSaveable { mutableStateOf(creativeIntention.defaultFilm ?: Film.CLEAN) }
    if (rollDialogOpen) {
        val activeRoll = operations.activeFilmRoll
        AlertDialog(onDismissRequest = { rollDialogOpen = false },
            title = { Text("Virtual film roll") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeRoll != null) {
                        Text(activeRoll.name)
                        Text("${activeRoll.remaining} of ${activeRoll.capacity} frames remaining")
                        Text(activeRoll.film.name)
                    } else {
                        OutlinedTextField(value = rollName, onValueChange = { rollName = it },
                            label = { Text("Roll name") }, singleLine = true)
                        Text("Film: ${film.name}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (capacity in listOf(12, 24, 36)) {
                                FilterChip(selected = rollCapacity == capacity, onClick = { rollCapacity = capacity },
                                    label = { Text("$capacity") })
                            }
                        }
                    }
                    operations.rollMessage?.let { Text(it) }
                }
            },
            confirmButton = {
                TextButton(enabled = !operations.captureBusy && (activeRoll != null || rollName.isNotBlank()),
                    onClick = {
                        if (activeRoll != null) operations.finishFilmRoll()
                        else operations.startFilmRoll(rollName, film, rollCapacity)
                        if (operations.rollMessage == null) rollDialogOpen = false
                    }) { Text(if (activeRoll != null) "Finish roll" else "Start roll") }
            },
            dismissButton = { TextButton(onClick = { rollDialogOpen = false }) { Text("Close") } })
    }
    var guide by remember {
        mutableStateOf(runCatching {
            CompositionGuide.valueOf(cameraPreferences.getString("composition_guide", CompositionGuide.AUTO.name)!!)
        }.getOrDefault(CompositionGuide.AUTO))
    }
    var volumeShutterEnabled by remember {
        mutableStateOf(cameraPreferences.getBoolean("volume_shutter_enabled", false))
    }
    var timerSeconds by remember {
        mutableIntStateOf(cameraPreferences.getInt("shutter_timer_seconds", 0).takeIf { it == 3 || it == 10 } ?: 0)
    }
    var timerHaptics by remember { mutableStateOf(cameraPreferences.getBoolean("timer_haptics_enabled", false)) }
    var voiceCues by remember { mutableStateOf(cameraPreferences.getBoolean("composition_voice", false)) }
    var hapticCues by remember { mutableStateOf(cameraPreferences.getBoolean("composition_haptics", false)) }
    var cueSettingsOpen by remember { mutableStateOf(false) }
    var manualMode by rememberSaveable { mutableStateOf(ShootingMode.STREET) }
    var automaticMode by remember { mutableStateOf(ShootingMode.STREET) }
    var cameraOperatingMode by remember(cameraPreferences) {
        mutableStateOf(CameraOperatingMode.fromPreference(
            cameraPreferences.getString(CameraOperatingMode.PreferenceKey, null)))
    }
    var autoEditEnabled by remember(cameraPreferences) {
        mutableStateOf(cameraPreferences.getBoolean("auto_edit_captures", false))
    }
    val autoEditCapture = autoEditEnabled && cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO
    var autoSceneEnabled by remember(cameraPreferences) {
        mutableStateOf(cameraPreferences.getBoolean("auto_scene_enabled", false))
    }
    val autoSceneActive = autoSceneEnabled && cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO
    var sceneAssist by rememberSaveable { mutableStateOf(false) }
    val analyzeScenes = sceneAssist || autoSceneActive
    var anchor by rememberSaveable { mutableStateOf(CompositionAnchor.AUTO) }
    var markingSubject by remember { mutableStateOf(false) }
    var manualSubject by remember { mutableStateOf<ManualSubject?>(null) }
    var referenceDialogOpen by rememberSaveable { mutableStateOf(false) }
    var aligningReference by remember { mutableStateOf(false) }
    var referenceMatchRequest by remember { mutableStateOf<Any?>(null) }
    var referenceMatchStatus by remember { mutableStateOf<String?>(null) }
    fun cancelReferenceMatch() {
        referenceMatchRequest = null
        referenceMatchStatus = null
    }
    LaunchedEffect(film) { cancelReferenceMatch() }
    var reading by remember { mutableStateOf<SceneReading?>(null) }
    val scene = reading?.scene
    val roll = if (granted) deviceRoll() else null
    var ready by remember { mutableStateOf(false) }
    var canFlip by remember { mutableStateOf(false) }
    val busy = operations.captureBusy
    var error by remember { mutableStateOf<String?>(null) }
    val captureMessage = operations.captureMessage
    val latestCapture = operations.latestCapturedPhoto
    val captureReview = operations.captureReview
    var retry by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<CameraSession?>(null) }
    val intentionEvidenceTracker = remember(session, creativeIntention) { CreativeIntentionEvidenceTracker() }
    var intentionEvidence by remember(intentionEvidenceTracker) { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(CameraZoom()) }
    var exposure by remember { mutableStateOf<ExposureCompensation?>(null) }
    var previewSettings by remember { mutableStateOf<PreviewSettings?>(null) }
    var exposureError by remember { mutableStateOf(false) }
    var exposureRequestId by remember { mutableIntStateOf(0) }
    var focusFeedback by remember { mutableStateOf<FocusFeedback?>(null) }
    var showFocusReticle by remember(focusFeedback) { mutableStateOf(focusFeedback != null) }
    var flashState by remember { mutableStateOf<CameraFlashState?>(null) }
    var cameraCapabilities by remember { mutableStateOf<CameraCapabilities?>(null) }
    var hdrState by remember { mutableStateOf(HdrState()) }
    var proState by remember { mutableStateOf(ProControlState()) }
    var proCapture by remember { mutableStateOf<ProVerification?>(null) }
    val proUpdating = proState.updating
    val manualExposureActive = proState.settings.exposure != null
    var pendingShutter by remember { mutableStateOf<PendingShutter?>(null) }
    var timerRequestId by remember { mutableIntStateOf(0) }
    var analysisAvailable by remember { mutableStateOf(false) }
    val mode = when {
        !autoSceneActive -> manualMode
        ready && analysisAvailable -> automaticMode
        else -> ShootingMode.STREET
    }
    val sceneModeTracker = remember(session, mode, autoSceneActive, sceneAssist, zoom.ratio) { SceneModeTracker() }
    var modeSuggestion by remember(sceneModeTracker) { mutableStateOf<SceneModeSuggestion?>(null) }
    var automaticEvidence by remember(sceneModeTracker) { mutableStateOf<ShootingMode?>(null) }
    var diagnosticsEnabled by remember {
        mutableStateOf(cameraPreferences.getBoolean("exposure_diagnostics_enabled", false))
    }
    var coachOpen by rememberSaveable { mutableStateOf(false) }
    var steadyShot by remember { mutableStateOf<SteadyShot?>(null) }
    var steadyMessage by remember { mutableStateOf<String?>(null) }
    var steadyCountdown by remember(steadyShot) { mutableStateOf(false) }
    val latestRoll by rememberUpdatedState(roll)
    val motion = rememberMotionMonitor(granted && ready)
    val subjectMotionTracker = remember(session, mode, zoom.ratio) { SubjectMotionTracker() }
    var subjectMotion by remember(subjectMotionTracker) { mutableStateOf<SubjectMotionEvidence?>(null) }
    LaunchedEffect(subjectMotionTracker, reading, motion.status) {
        subjectMotion = subjectMotionTracker.update(reading, motion.status, SystemClock.elapsedRealtime())
    }
    val proLightTracker = remember(session, mode, zoom.ratio, exposure?.index, proState.settings, flashState?.mode, latestCapture) {
        ExposureStability(ProShotCoach::classify)
    }
    var proLight by remember(proLightTracker) { mutableStateOf<ExposureSuggestion?>(null) }
    val assistMode = cameraOperatingMode.exposureAssist
    // Allow one automatic correction before rechecking the light for the next shot.
    var autoArmed by rememberSaveable { mutableStateOf(false) }
    var assistUpdating by remember { mutableStateOf(false) }
    var assistMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val stability = remember(session, mode, zoom.ratio, exposure?.index, assistMode, autoArmed, latestCapture) {
        if (assistMode == ExposureAssistMode.AUTO) ExposureStability(SmartExposure::classifyAutomatic)
        else ExposureStability()
    }
    var suggestion by remember(stability) { mutableStateOf<ExposureSuggestion?>(null) }
    val intentionCapabilities = IntentionCameraCapabilities(
        exposureCompensationSupported = exposure?.supported,
        tapFocusSupported = cameraCapabilities?.autofocusMetering
    )
    val intentionDecision = CreativeIntentionPolicy.resolve(
        creativeIntention, film, intentionCapabilities, intentionEvidence)
    val assistAllowed = granted && ready && analysisAvailable && !busy && pendingShutter == null &&
        !aligningReference && !markingSubject && !referenceDialogOpen && !cueSettingsOpen && !coachOpen &&
        !assistUpdating && !proUpdating && steadyShot == null
        && intentionDecision.exposureCompensationAdviceAllowed && (!autoSceneActive || automaticEvidence == mode)
    val suggestedIndex = suggestion?.takeIf { intentionDecision.exposureCompensationAdviceAllowed }
        ?.let { SmartExposure.target(it, exposure, automatic = assistMode == ExposureAssistMode.AUTO) }

    fun proGuideReady(): Boolean = cameraOperatingMode == CameraOperatingMode.PRO && ready && !hdrState.active &&
        !operations.captureBusy && pendingShutter == null && steadyShot == null && !proState.updating &&
        !assistUpdating && flashState?.updating != true && !aligningReference && !markingSubject &&
        !referenceDialogOpen && !cueSettingsOpen && !coachOpen &&
        owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    val checkProLight = proGuideReady() && analysisAvailable
    LaunchedEffect(proLightTracker, reading, checkProLight) {
        if (!checkProLight) proLightTracker.clear()
        proLight = if (checkProLight) proLightTracker.update(reading, SystemClock.elapsedRealtime(), mode) else null
    }

    fun proShotAdvice(now: Long, recentMovement: Boolean): ProShotAdvice {
        if (!proGuideReady()) return ProShotAdvice()
        val light = SceneReading.accept(reading, now)?.let { ProShotCoach.classify(it.scene, mode) }
            ?.takeIf { it == proLight }
        val manualAllowed = flashState?.mode.let { it == null || it == CameraFlashMode.OFF }
        return ProShotCoach.advise(mode, light, previewSettings, recentMovement, manualExposureActive,
            cameraCapabilities?.pro?.exposure?.takeIf { manualAllowed }, exposure, now,
            sustainedPreviewMotion = SceneReading.accept(reading, now)?.scene?.previewMotion?.let {
                it.substantialChange && it.consecutiveChanges >= 3
            } == true,
            phoneSteady = motion.tracker.status(now) == Steadiness.STEADY)
    }

    val livePhotographyAdvice = LivePhotographyAdvisor.advise(
        mode = mode,
        operatingMode = cameraOperatingMode,
        reading = reading,
        preview = previewSettings,
        exposureSuggestion = if (cameraOperatingMode == CameraOperatingMode.PRO) proLight else suggestion,
        compensation = exposure,
        capabilities = cameraCapabilities,
        proSettings = proState.settings,
        phoneSteadiness = motion.tracker.status(SystemClock.elapsedRealtime()),
        nowMillis = SystemClock.elapsedRealtime(),
        manualExposureAllowed = flashState?.mode.let { it == null || it == CameraFlashMode.OFF },
        subjectMotion = subjectMotion
    )

    fun changeProCompensation(target: Int, lockShutter: Boolean = false, updateSlider: Boolean = false) {
        val active = session ?: return
        val current = exposure ?: return
        if (!CameraControlPolicy.allowsExposureChange(cameraOperatingMode, current.supported,
                autoCorrectionArmed = false, source = ExposureRequestSource.PRO_CONTROL)) return
        if (lockShutter) {
            assistUpdating = true
            proLightTracker.clear()
            proLight = null
        }
        if (updateSlider) exposure = current.copy(index = target)
        exposureError = false
        val requestId = ++exposureRequestId
        active.setExposureCompensationIndex(target, ExposureRequestSource.PRO_CONTROL) { success ->
            if (requestId == exposureRequestId && session === active) {
                if (lockShutter) assistUpdating = false
                exposureError = !success
            }
        }
    }

    fun applyProShotAdvice(adjustment: ProShotAdjustment) {
        val now = SystemClock.elapsedRealtime()
        if (proShotAdvice(now, motion.tracker.hasRecentMovement(now)).adjustment != adjustment) return
        when (adjustment) {
            is ProShotAdjustment.Manual -> session?.setProSettings(proState.settings.copy(exposure = adjustment.exposure))
            is ProShotAdjustment.Compensation -> changeProCompensation(adjustment.index, lockShutter = true)
        }
    }

    LaunchedEffect(intentionEvidenceTracker, reading, creativeIntention) {
        intentionEvidence = intentionEvidenceTracker.update(
            creativeIntention, reading, SystemClock.elapsedRealtime())
    }

    fun selectCreativeIntention(next: CreativeIntention) {
        if (creativeIntention == next) return
        creativeIntention = next
        cameraPreferences.edit().putString(CreativeIntention.PreferenceKey, next.name).apply()
        steadyShot = null
        autoArmed = false
        assistUpdating = false
        exposureRequestId++
        session?.invalidateExposureRequests()
        stability.clear()
        suggestion = null
        intentionEvidenceTracker.clear()
        intentionEvidence = false
        val decision = CreativeIntentionPolicy.resolve(next, film, intentionCapabilities, false)
        if (film != decision.recipe.film) film = decision.recipe.film
        operations.clearCaptureMessage()
    }

    fun selectCameraOperatingMode(next: CameraOperatingMode) {
        if (cameraOperatingMode == next) return
        cameraOperatingMode = next
        session?.setOperatingMode(next)
        cameraPreferences.edit().putString(CameraOperatingMode.PreferenceKey, next.name).apply()
        exposureRequestId++
        assistUpdating = false
        steadyShot = null
        stability.clear()
        suggestion = null
        autoArmed = false
        assistMessage = null
        if (next != CameraOperatingMode.INTELLIGENT_AUTO) return

        val active = session
        val current = exposure
        if (active == null || current?.supported != true || current.index == 0) {
            autoArmed = ready && analysisAvailable && intentionDecision.exposureCompensationAdviceAllowed
            return
        }
        if (!CameraControlPolicy.allowsExposureChange(next, current.supported, autoCorrectionArmed = false,
                source = ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO)) return
        assistUpdating = true
        exposureError = false
        val requestId = ++exposureRequestId
        val selectedIntention = creativeIntention
        active.setExposureCompensationIndex(0, ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO) { success ->
            if (requestId == exposureRequestId && session === active && cameraOperatingMode == next &&
                creativeIntention == selectedIntention) {
                assistUpdating = false
                exposureError = !success
                autoArmed = success && ready && analysisAvailable &&
                    intentionDecision.exposureCompensationAdviceAllowed
                assistMessage = if (success) null else "Could not reset manual exposure. Use Pro controls."
            }
        }
    }

    fun applyExposureAdvice(target: Int) {
        val active = session ?: return
        val source = when (assistMode) {
            ExposureAssistMode.AUTO -> ExposureRequestSource.AUTO_EVIDENCE
            ExposureAssistMode.GUIDED -> ExposureRequestSource.GUIDED_CONFIRMATION
            ExposureAssistMode.MANUAL -> return
        }
        if (!CameraControlPolicy.allowsExposureChange(cameraOperatingMode,
                exposureCompensationSupported = exposure?.supported == true,
                autoCorrectionArmed = autoArmed,
                source = source)) return
        if (!assistAllowed || operations.captureBusy || pendingShutter != null || steadyShot != null ||
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val fresh = SceneReading.accept(reading, SystemClock.elapsedRealtime()) ?: return
        val current = exposure ?: return
        val stable = stability.update(fresh, SystemClock.elapsedRealtime(), mode) ?: return
        if (stable != suggestion || SmartExposure.target(stable, current, automatic = assistMode == ExposureAssistMode.AUTO) != target ||
            target == current.index) return
        val requestWasArmed = autoArmed
        autoArmed = false
        assistUpdating = true
        exposureError = false
        assistMessage = "Applying exposure suggestion…"
        val requestId = ++exposureRequestId
        active.setExposureCompensationIndex(target, source, autoCorrectionArmed = requestWasArmed) { success ->
            if (requestId == exposureRequestId && session === active) {
                assistUpdating = false
                exposureError = !success
                assistMessage = if (success) "Exposure adjusted. Check the preview before shooting."
                    else "Could not apply exposure. Use manual controls."
            }
        }
    }

    fun applyLiveProCompensation(target: Int) {
        val now = SystemClock.elapsedRealtime()
        if (!proGuideReady() || cameraOperatingMode != CameraOperatingMode.PRO ||
            proState.settings.exposure != null) return
        val latestTarget = LivePhotographyAdvisor.advise(
            mode = mode,
            operatingMode = cameraOperatingMode,
            reading = reading,
            preview = previewSettings,
            exposureSuggestion = proLight,
            compensation = exposure,
            capabilities = cameraCapabilities,
            proSettings = proState.settings,
            phoneSteadiness = motion.tracker.status(now),
            nowMillis = now,
            manualExposureAllowed = flashState?.mode.let { it == null || it == CameraFlashMode.OFF },
            subjectMotion = subjectMotion
        )?.exposureCompensationTarget
        if (latestTarget != target) return
        changeProCompensation(target, lockShutter = true)
    }

    fun applyLiveManualExposure(target: com.aperture.photo.camera.ManualExposure) {
        val now = SystemClock.elapsedRealtime()
        if (!proGuideReady() || cameraOperatingMode != CameraOperatingMode.PRO ||
            proState.settings.exposure != null ||
            flashState?.mode.let { it != null && it != CameraFlashMode.OFF }) return
        val latestTarget = LivePhotographyAdvisor.advise(
            mode = mode,
            operatingMode = cameraOperatingMode,
            reading = reading,
            preview = previewSettings,
            exposureSuggestion = proLight,
            compensation = exposure,
            capabilities = cameraCapabilities,
            proSettings = proState.settings,
            phoneSteadiness = motion.tracker.status(now),
            nowMillis = now,
            manualExposureAllowed = true,
            subjectMotion = subjectMotion
        )?.manualExposureTarget
        if (latestTarget != target) return
        val next = proState.settings.copy(exposure = target)
        if (cameraCapabilities?.pro?.supports(next) != true) return
        session?.setProSettings(next)
    }

    LaunchedEffect(stability, reading, assistAllowed, assistMode) {
        if (!assistAllowed || assistMode == ExposureAssistMode.MANUAL ||
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            stability.clear()
            suggestion = null
            return@LaunchedEffect
        }
        suggestion = stability.update(reading, SystemClock.elapsedRealtime(), mode)
    }
    LaunchedEffect(suggestion, suggestedIndex, assistAllowed, autoArmed, assistMode) {
        if (assistMode == ExposureAssistMode.AUTO && autoArmed && assistAllowed) {
            suggestedIndex?.let { applyExposureAdvice(it) }
        }
    }
    LaunchedEffect(session, ready, cameraOperatingMode, creativeIntention, mode, latestCapture,
        intentionEvidence, analysisAvailable, intentionDecision.exposureCompensationAdviceAllowed) {
        if (!ready) {
            if (assistUpdating) exposureRequestId++
            assistUpdating = false
            autoArmed = false
            assistMessage = null
        } else {
            autoArmed = cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO &&
                analysisAvailable && intentionDecision.exposureCompensationAdviceAllowed
            if (autoArmed) assistMessage = null
        }
    }
    val steadyAllowed = granted && ready && analysisAvailable && !busy && !assistUpdating && !proUpdating &&
        pendingShutter == null && timerSeconds == 0 && !aligningReference && !markingSubject && manualSubject == null &&
        !referenceDialogOpen && !cueSettingsOpen && !coachOpen && flashState?.updating != true
    val currentSteadyAllowed by rememberUpdatedState(steadyAllowed)
    val currentSettingsMatch by rememberUpdatedState(steadyShot?.let {
        it.session === session && it.film == film && it.mode == mode && it.zoom == zoom.ratio &&
            it.exposureIndex == exposure?.index && it.flash == flashState?.mode && it.timer == timerSeconds &&
            it.anchor == anchor
    } == true)
    fun cancelSteadyShot(message: String = "Steady shot cancelled.") {
        steadyShot = null
        steadyMessage = message
    }
    LaunchedEffect(steadyMessage) {
        val message = steadyMessage ?: return@LaunchedEffect
        delay(4_000L)
        if (steadyMessage == message) steadyMessage = null
    }
    LaunchedEffect(steadyShot) {
        val shot = steadyShot ?: return@LaunchedEffect
        val shutter = SteadyShutter(shot.armedAt)
        val framing = FramingStabilityTracker(shot.armedAt, shot.mode, shot.anchor)
        while (steadyShot === shot) {
            val now = SystemClock.elapsedRealtime()
            if (!currentSteadyAllowed || !currentSettingsMatch ||
                !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                !motion.tracker.available) {
                cancelSteadyShot()
                break
            }
            val focusReady = focusFeedback?.let {
                it.requestId == shot.focusRequestId && it.canAuthorizeCapture(now)
            } == true
            if (!focusReady) {
                cancelSteadyShot("Focus expired or changed. Tap to focus and arm again.")
                break
            }
            if (motion.tracker.hasStaleSamples(now)) {
                cancelSteadyShot("Sensor readings stopped. Use the shutter or try again.")
                break
            }
            val sample = reading
            val framingReady = framing.update(sample, latestRoll, now)
            val quietThroughout = shutter.countdownStartedAt?.let(motion.tracker::stayedQuietSince) ?: true
            val evidenceReady = sample != null && quietThroughout &&
                motion.tracker.canCapture(shot.armedAt, now, framingReady, focusReady)
            when (shutter.update(now, evidenceReady)) {
                SteadyShutterStep.WAITING -> Unit
                SteadyShutterStep.COUNTDOWN -> steadyCountdown = true
                SteadyShutterStep.LOST_EVIDENCE -> {
                    cancelSteadyShot("Framing or steadiness changed. Arm again when ready.")
                    break
                }
                SteadyShutterStep.TIMED_OUT -> {
                    cancelSteadyShot("Steady shot timed out. Try again or use the shutter.")
                    break
                }
                SteadyShutterStep.CAPTURE -> {
                    val observed = checkNotNull(sample)
                    steadyShot = null
                    steadyMessage = null
                    operations.capture(shot.film, autoEdit = shot.autoEdit) { file, complete ->
                        shot.session.takeSteadyPhoto(file, observed, shot.mode, shot.focusRequestId, shot.zoom, complete)
                    }
                    break
                }
                SteadyShutterStep.FINISHED -> break
            }
            delay(75)
        }
    }
    val modeSuggestAllowed = analyzeScenes && granted && ready && analysisAvailable && !busy &&
        pendingShutter == null && steadyShot == null && !assistUpdating && !proUpdating &&
        !aligningReference && !markingSubject && !referenceDialogOpen && !cueSettingsOpen && !coachOpen && !moreMenuOpen && !rollDialogOpen &&
        (!autoSceneActive || manualSubject == null)
    fun applyShootingMode(next: ShootingMode) {
        if (mode != next) {
            exposureRequestId++
            assistUpdating = false
            session?.invalidateExposureRequests()
            steadyShot = null
            reading = null
            autoArmed = false
            assistMessage = null
            sceneModeTracker.clear()
            modeSuggestion = null
        }
        session?.shootingMode = next
    }
    fun setAutoSceneEnabled(enabled: Boolean, next: ShootingMode) {
        applyShootingMode(next)
        sceneModeTracker.clear()
        reading = null
        automaticMode = ShootingMode.STREET
        autoSceneEnabled = enabled
        cameraPreferences.edit().putBoolean("auto_scene_enabled", enabled).apply()
        session?.sceneAssist = sceneAssist || enabled
    }
    fun changeMode(next: ShootingMode) {
        if (autoSceneActive) setAutoSceneEnabled(false, next) else applyShootingMode(next)
        manualMode = next
        operations.clearCaptureMessage()
    }
    fun chooseCaptureFilm(next: Film) {
        steadyShot = null
        selectCreativeIntention(CreativeIntention.ANALOG)
        film = next
        operations.clearCaptureMessage()
    }
    fun flipCamera() {
        steadyShot = null
        operations.clearCaptureMessage()
        session?.flip()
    }

    fun canSwitchAutomaticScene(): Boolean = modeSuggestAllowed && autoSceneEnabled && !operations.captureBusy && !assistUpdating &&
        cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO &&
        pendingShutter == null && steadyShot == null && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    LaunchedEffect(session, ready, analysisAvailable, autoSceneActive) {
        if (!ready || !analysisAvailable || !autoSceneActive) automaticMode = ShootingMode.STREET
    }
    LaunchedEffect(sceneModeTracker, reading, modeSuggestAllowed) {
        if (!modeSuggestAllowed || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            sceneModeTracker.clear()
            modeSuggestion = null
            automaticEvidence = null
        } else if (autoSceneActive) {
            val selected = sceneModeTracker.automaticMode(reading, SystemClock.elapsedRealtime())
            automaticEvidence = selected
            if (selected != null && selected != mode && canSwitchAutomaticScene()) {
                applyShootingMode(selected)
                automaticMode = selected
            }
        } else {
            modeSuggestion = sceneModeTracker.update(reading, SystemClock.elapsedRealtime())
                ?.takeIf { it.mode != mode }
        }
    }
    val automaticSceneConfirmed = automaticEvidence == mode
    LaunchedEffect(sceneModeTracker, autoSceneActive, modeSuggestAllowed, mode, automaticSceneConfirmed) {
        if (autoSceneActive && modeSuggestAllowed && mode != ShootingMode.STREET && !automaticSceneConfirmed) {
            // Give the analyzer enough time to rebuild confidence after a mode change.
            delay(2_500)
            if (automaticEvidence != mode && canSwitchAutomaticScene()) {
                applyShootingMode(ShootingMode.STREET)
                automaticMode = ShootingMode.STREET
            }
        }
    }
    val advice = Composition.advice(scene, roll, mode, analysisAvailable, anchor, manualSubject != null)
    val cueAvailability = CameraCueFeedback(
        voiceOn = voiceCues,
        hapticsOn = hapticCues,
        allowed = granted && ready && analysisAvailable && !busy && pendingShutter == null && steadyShot == null &&
            captureMessage == null && !markingSubject && manualSubject == null && !aligningReference &&
            !referenceDialogOpen && !cueSettingsOpen && !coachOpen,
        mode = mode,
        anchor = anchor,
        reading = reading,
        cue = advice.cue
    )

    fun requestShutter() {
        if (steadyShot != null) { cancelSteadyShot(); return }
        if (pendingShutter != null) {
            pendingShutter = null
            return
        }
        if (!ready || !granted || busy || assistUpdating || proState.updating) return
        val active = session ?: return
        cancelReferenceMatch()
        steadyMessage = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (timerSeconds == 0) operations.capture(film, autoEdit = autoEditCapture, request = active::takePhoto)
        else pendingShutter = PendingShutter(SelfTimer.start(++timerRequestId, timerSeconds), film, active, autoEditCapture)
    }

    BackHandler(enabled = busy || steadyShot != null || pendingShutter != null || aligningReference || markingSubject) {
        if (steadyShot != null) cancelSteadyShot()
        else if (pendingShutter != null) pendingShutter = null
        else if (aligningReference) {
            cancelReferenceMatch()
            aligningReference = false
        }
        else if (markingSubject) markingSubject = false
    }

    val dispatchVolumeShutter by rememberUpdatedState {
        if (!VolumeShutterPolicy.shouldCapture(volumeShutterEnabled, ready, granted,
                busy || assistUpdating || proUpdating || coachOpen, session != null,
                if (pendingShutter == null && steadyShot == null) 0 else 1)) false
        else {
            requestShutter()
            true
        }
    }
    DisposableEffect(onVolumeShutterChanged) {
        onVolumeShutterChanged { dispatchVolumeShutter() }
        onDispose { onVolumeShutterChanged(null) }
    }

    LaunchedEffect(previewSettings) {
        val accepted = previewSettings ?: return@LaunchedEffect
        delay((1_000L - (SystemClock.elapsedRealtime() - accepted.sampledAtMillis)).coerceIn(0L, 1_000L))
        if (previewSettings === accepted) previewSettings = null
    }

    LaunchedEffect(reading) {
        val accepted = reading ?: return@LaunchedEffect
        delay(accepted.remainingMillis(SystemClock.elapsedRealtime()))
        if (reading === accepted) reading = null
    }

    LaunchedEffect(focusFeedback) {
        val accepted = focusFeedback ?: return@LaunchedEffect
        delay(1_800L)
        if (focusFeedback !== accepted) return@LaunchedEffect
        showFocusReticle = false
        if (accepted.status == FocusStatus.SUCCESS) {
            val remaining = accepted.requestedAt + FocusFeedback.CaptureWindowMillis - SystemClock.elapsedRealtime()
            delay(remaining.coerceAtLeast(0L))
        }
        if (focusFeedback === accepted) focusFeedback = null
    }

    LaunchedEffect(pendingShutter?.countdown?.id) {
        val request = pendingShutter ?: return@LaunchedEffect
        var countdown = request.countdown
        while (true) {
            delay(1_000)
            val active = pendingShutter?.takeIf { it.countdown.id == request.countdown.id }
                ?: return@LaunchedEffect
            when (val step = SelfTimer.advance(countdown)) {
                is SelfTimerStep.Continue -> {
                    countdown = step.countdown
                    pendingShutter = active.copy(countdown = countdown)
                    if (timerHaptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                SelfTimerStep.Capture -> {
                    pendingShutter = null
                    if (ready && granted && session === active.session && !operations.captureBusy &&
                        owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        operations.capture(active.film, autoEdit = active.autoEdit, request = active.session::takePhoto)
                    }
                    return@LaunchedEffect
                }
            }
        }
    }

    LaunchedEffect(referenceMatchRequest, aligningReference, session, reference.matchImage) {
        val request = referenceMatchRequest ?: return@LaunchedEffect
        if (!aligningReference) return@LaunchedEffect
        val active = session
        val input = reference.matchImage
        if (active == null || input == null) {
            referenceMatchRequest = null
            referenceMatchStatus = "Preview unavailable."
            return@LaunchedEffect
        }
        val sample = active.sampleReferencePreview()
        val sampledAt = SystemClock.elapsedRealtime()
        val result = sample?.let { withContext(Dispatchers.Default) {
            ReferenceMatcher.match(input, it) { ensureActive() }
        } }
        if (referenceMatchRequest !== request || !aligningReference || !ready || session !== active ||
            reference.matchImage !== input || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            return@LaunchedEffect
        }
        referenceMatchStatus = when {
            result == null || SystemClock.elapsedRealtime() - sampledAt >= SceneReading.MaxAgeMillis ->
                "Preview unavailable. Hold still and try again."
            result is ReferenceMatch.Aligned -> {
                reference.alignment = result.alignment
                val status = if (result.alignment.perspective == null) "Strong match. Overlay aligned."
                    else "Strong match. Overlay perspective adjusted."
                listOfNotNull(status, result.appearance.previewNote(film)).joinToString(" ")
            }
            result == ReferenceMatch.Uncertain.LOW_DETAIL -> "Too little detail across the viewfinder."
            result == ReferenceMatch.Uncertain.AMBIGUOUS -> "Several alignments look similar. Align manually."
            result == ReferenceMatch.Uncertain.SEARCH_LIMIT -> "The position, scale, or rotation is outside the match range."
            else -> "No reliable match. Try a closer framing or align manually."
        }
        referenceMatchRequest = null
    }

    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = cameraPermission(context)
            else if (event == Lifecycle.Event.ON_PAUSE) {
                cancelReferenceMatch()
                pendingShutter = null
                steadyShot = null
                steadyMessage = null
                markingSubject = false
                manualSubject = null
                autoArmed = false
                assistMessage = null
                reading = null
                previewSettings = null
                sceneModeTracker.clear()
                modeSuggestion = null
                coachOpen = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val viewfinder: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xff080b09))) {
            if (granted) {
                key(retry) {
                    val preview = remember(context) {
                        PreviewView(context).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    }
                    AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
                    DisposableEffect(preview, owner) {
                        val connection = CameraSession(preview, owner, { next ->
                            reading = if (ready) SceneReading.accept(next, SystemClock.elapsedRealtime()) else null
                        }, { active, flip, hasAnalysis ->
                                ready = active
                                canFlip = flip
                                analysisAvailable = hasAnalysis
                                if (!active) {
                                    cancelReferenceMatch()
                                    steadyShot = null
                                    reading = null
                                    previewSettings = null
                                    pendingShutter = null
                                    markingSubject = false
                                    manualSubject = null
                                }
                        }, {
                            if (zoom.ratio != it.ratio) {
                                cancelReferenceMatch()
                                manualSubject = null
                                reading = null
                            }
                            zoom = it
                        }, { exposure = it }, { focusFeedback = it }, { flashState = it }, { error = it },
                            { next -> previewSettings = next?.takeIf {
                                ready && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                                    it.fresh(SystemClock.elapsedRealtime())
                            } }, { cameraCapabilities = it }, { hdrState = it },
                            onProState = { proState = it }, onProCapture = { proCapture = it })
                        connection.setOperatingMode(cameraOperatingMode)
                        session = connection
                        onDispose {
                            cancelReferenceMatch()
                            steadyShot = null
                            connection.close()
                            previewSettings = null
                            reading = null
                            session = null
                        }
                    }
                    SideEffect {
                        session?.let { connection ->
                            connection.setFilm(film)
                            connection.shootingMode = mode
                            connection.sceneAssist = analyzeScenes
                            connection.portraitDetectionEnabled = creativeIntention == CreativeIntention.PORTRAIT
                        }
                    }
                }

                if (ready) {
                    if (film.vignette > 0f) {
                        Canvas(Modifier.matchParentSize()) {
                            scaleToVignette(film.vignette)
                        }
                    }
                    reference.image?.let { image ->
                        CameraReferenceOverlay(image, reference.alignment, reference.opacity, Modifier.matchParentSize())
                    }
                    val viewfinderGestures = if (aligningReference) {
                        Modifier.pointerInput(reference) {
                            detectTransformGestures { center, pan, zoomChange, rotationChange ->
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                if (width > 0 && height > 0) {
                                    cancelReferenceMatch()
                                    reference.alignment = reference.alignment.transform(
                                        center.x / width - .5f, center.y / height - .5f,
                                        pan.x / width, pan.y / height, zoomChange,
                                        rotationChange, viewAspect = width / height
                                    )
                                }
                            }
                        }
                    } else if (markingSubject) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures { tap ->
                                ManualSubject.fromTap(tap.x, tap.y, size.width, size.height)?.let {
                                    manualSubject = it
                                    markingSubject = false
                                }
                            }
                        }
                    } else {
                        Modifier.pointerInput(session) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                if (zoomChange != 1f) { steadyShot = null; session?.zoomBy(zoomChange) }
                            }
                        }.pointerInput(session) {
                            detectTapGestures { tap ->
                                if (proState.settings.focusDiopters == null) {
                                    steadyShot = null
                                    session?.focus(tap.x / size.width, tap.y / size.height)
                                }
                            }
                        }
                    }
                    GuideOverlay(scene, roll, mode, guide, anchor, manualSubject, markingSubject,
                        Modifier.matchParentSize().then(viewfinderGestures).cameraViewfinderAccessibility(
                            focusAvailable = cameraCenterFocusAvailable(
                                ready = ready,
                                aligningReference = aligningReference,
                                markingSubject = markingSubject,
                                manualFocusActive = proState.settings.focusDiopters != null,
                                proUpdating = proState.updating,
                                autofocusSupported = cameraCapabilities?.autofocusMetering == true
                            ),
                            onFocus = { steadyShot = null; session?.focus(.5f, .5f) }
                        ))
                    if (showFocusReticle) focusFeedback?.let { TapFocusOverlay(it, Modifier.matchParentSize()) }
                    if (hdrState.active) {
                        Text("HDR", color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                                .background(Color.Black.copy(alpha = .75f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                    if (diagnosticsEnabled && analysisAvailable) {
                        ExposureDiagnosticsOverlay(scene?.exposureDiagnostics,
                            Modifier.align(Alignment.TopEnd).padding(10.dp))
                    }
                    pendingShutter?.let { pending ->
                        Column(Modifier.align(Alignment.Center)
                            .clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = .76f))
                            .padding(horizontal = 28.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${pending.countdown.secondsRemaining}", color = Color.White,
                                fontSize = 40.sp, fontWeight = FontWeight.Light)
                            Text("Tap shutter or Back to cancel", color = Color.White, fontSize = 11.sp)
                        }
                    }
                    if (aligningReference) {
                        ReferenceAlignmentControls(
                            canMatch = analysisAvailable && reference.matchImage != null,
                            enabled = !busy && pendingShutter == null,
                            matching = referenceMatchRequest != null,
                            status = referenceMatchStatus,
                            onMatch = {
                                referenceMatchStatus = null
                                referenceMatchRequest = Any()
                            },
                            onReset = {
                                cancelReferenceMatch()
                                reference.alignment = ReferenceAlignment.Centered
                            },
                            onDone = {
                                cancelReferenceMatch()
                                aligningReference = false
                            },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                                .background(Color(0xf21b201d), RoundedCornerShape(16.dp))
                        )
                    } else Column(Modifier.align(Alignment.BottomCenter).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        val hint = if (markingSubject) "Tap the subject to mark it · Back to cancel"
                        else if (steadyShot != null && steadyCountdown) "Taking photo in 1 second · shutter cancels"
                        else if (steadyShot != null) "Auto capture armed · checking framing and steadiness"
                        else captureMessage ?: steadyMessage ?: advice.text
                        CameraFramingHint(hint,
                            screenReaderActive = cueAvailability.screenReaderActive && !markingSubject && steadyShot == null &&
                                captureMessage == null,
                            announcedCue = cueAvailability.announcedCue,
                            announceStatus = !markingSubject &&
                                (captureMessage != null || steadyMessage != null || steadyShot != null),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = .75f))
                                .padding(horizontal = 14.dp, vertical = 8.dp))
                        if (captureReview != null) {
                            val automaticallyEdited = captureReview.outcome == CaptureOutcome.AUTO_EDITED
                            TextButton(onClick = {
                                operations.clearCaptureMessage()
                                onReviewCapture(captureReview.photo, !automaticallyEdited)
                            }) { Text(if (automaticallyEdited) "Review auto edit" else "Review enhancement") }
                        }
                    }
                } else if (error == null) {
                    if (busy) Text("Finishing capture…", Modifier.align(Alignment.Center))
                    else CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), strokeWidth = 2.dp)
                }
                error?.let { message ->
                    CameraPrompt(message, "Retry", Modifier.align(Alignment.Center)) {
                        error = null
                        retry++
                    }
                }
            } else {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CameraPrompt("Allow camera access to use the viewfinder.", "Enable camera") {
                        permission.launch(Manifest.permission.CAMERA)
                    }
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)))
                    }) { Text("App settings") }
                }
            }
        }
    }

    val controls: @Composable () -> Unit = {
        if (granted) {
            Text("Camera mode", style = MaterialTheme.typography.titleSmall)
            CameraOperatingModePicker(cameraOperatingMode,
                enabled = ready && !hdrState.active && !busy && pendingShutter == null && !assistUpdating && !proUpdating,
                onSelect = ::selectCameraOperatingMode)
            if (!hdrState.active) Text(cameraOperatingMode.description, style = MaterialTheme.typography.bodySmall)
            livePhotographyAdvice?.let { advice ->
                Column(
                    Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Live setting match", style = MaterialTheme.typography.titleSmall)
                    Text(advice.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    advice.observedSettings?.let { Text("Observed · $it", style = MaterialTheme.typography.bodySmall) }
                    Text(advice.explanation, style = MaterialTheme.typography.bodySmall)
                    advice.recommendedSettings?.let { Text("Try · $it", style = MaterialTheme.typography.bodySmall) }
                    advice.exposureCompensationTarget?.let { target ->
                        when (cameraOperatingMode) {
                            CameraOperatingMode.GUIDED -> TextButton(
                                enabled = assistAllowed && !busy && !assistUpdating,
                                onClick = { applyExposureAdvice(target) }
                            ) { Text("Apply exposure suggestion") }
                            CameraOperatingMode.PRO -> TextButton(
                                enabled = proGuideReady() && !proState.updating,
                                onClick = { applyLiveProCompensation(target) }
                            ) { Text("Apply exposure suggestion") }
                            CameraOperatingMode.INTELLIGENT_AUTO -> Text(
                                "Intelligent Auto uses a bounded correction only while the preview evidence remains stable.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    advice.manualExposureTarget?.let { target ->
                        TextButton(
                            enabled = proGuideReady() && !proState.updating &&
                                cameraCapabilities?.pro?.supports(proState.settings.copy(exposure = target)) == true,
                            onClick = { applyLiveManualExposure(target) }
                        ) { Text("Apply ${com.aperture.photo.camera.shutterLabel(target.shutterNanos)} · ISO ${target.iso}") }
                    }
                }
            }
            if (cameraOperatingMode == CameraOperatingMode.PRO && !hdrState.active) {
                ProSettingsPanel(cameraCapabilities, proState, previewSettings, mode,
                    enabled = ready && !busy && pendingShutter == null && steadyShot == null &&
                        !assistUpdating && flashState?.updating != true && !aligningReference && !markingSubject,
                    manualExposureAllowed = flashState?.mode.let { it == null || it == CameraFlashMode.OFF },
                    lastCapture = proCapture,
                    submit = { session?.setProSettings(it) },
                    shotAdvice = proShotAdvice(SystemClock.elapsedRealtime(), motion.recentMovement),
                    applyShotAdvice = ::applyProShotAdvice)
            }
            if (cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto edit", style = MaterialTheme.typography.titleSmall)
                        Text("Save a reversible tonal edit after each shot when supported by the photo.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = autoEditEnabled, enabled = !busy && pendingShutter == null && steadyShot == null,
                        onCheckedChange = {
                            autoEditEnabled = it
                            cameraPreferences.edit().putBoolean("auto_edit_captures", it).apply()
                        }, modifier = Modifier.semantics { contentDescription = "Auto edit captures" })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val modePickerEnabled = !busy && pendingShutter == null && steadyShot == null && !assistUpdating
                if (cameraOperatingMode == CameraOperatingMode.INTELLIGENT_AUTO) {
                    FilterChip(selected = autoSceneActive,
                        enabled = modePickerEnabled && (autoSceneActive || (ready && analysisAvailable)),
                        onClick = {
                            val enable = !autoSceneActive
                            setAutoSceneEnabled(enable, if (enable) ShootingMode.STREET else manualMode)
                        }, label = { Text("Auto scene") })
                }
                ShootingMode.entries.forEach { item ->
                    FilterChip(selected = !autoSceneActive && item == mode, enabled = modePickerEnabled, onClick = {
                        changeMode(item)
                    }, label = { Text(item.title) })
                }
            }
            if (autoSceneActive) {
                Text(if (ready && !analysisAvailable) "Scene analysis unavailable. Using Street framing."
                    else "Auto scene · ${mode.title} framing",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("Creative intention", style = MaterialTheme.typography.titleSmall)
            CreativeIntentionPicker(selected = creativeIntention, enabled = !busy && pendingShutter == null,
                onSelect = ::selectCreativeIntention, modifier = Modifier.fillMaxWidth())
            Text(intentionDecision.status, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            intentionDecision.suggestedMode?.takeIf { it != mode }?.let { suggestedMode ->
                TextButton(enabled = ready && !busy && pendingShutter == null,
                    onClick = { changeMode(suggestedMode) }) {
                    Text("Use ${suggestedMode.title} framing")
                }
            }
            if (!autoSceneActive) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Scene suggestions", style = MaterialTheme.typography.titleSmall)
                    Text("Optional offline face and lighting checks", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = sceneAssist, enabled = ready && analysisAvailable && !busy &&
                    pendingShutter == null && steadyShot == null && !assistUpdating,
                    onCheckedChange = { enabled ->
                        sceneAssist = enabled
                        session?.sceneAssist = enabled
                        reading = null
                        sceneModeTracker.clear()
                        modeSuggestion = null
                    }, modifier = Modifier.semantics { contentDescription = "Scene mode suggestions" })
            }
            if (sceneAssist && !autoSceneActive) {
                val offered = modeSuggestion
                if (offered != null && modeSuggestAllowed) {
                    Text(offered.reason, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        val latest = sceneModeTracker.update(reading, SystemClock.elapsedRealtime())
                        if (modeSuggestAllowed && latest == offered &&
                            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) changeMode(offered.mode)
                    }) { Text("Try ${offered.mode.title} mode") }
                } else Text(if (!analysisAvailable) "Preview analysis unavailable on this lens."
                    else "No different mode confidently suggested. Choose any mode manually.",
                    style = MaterialTheme.typography.bodySmall)
            }
            TextButton(enabled = ready && !busy && pendingShutter == null && !assistUpdating &&
                !markingSubject && !aligningReference, onClick = {
                    steadyShot = null
                    coachOpen = true
                }) { Text("Shooting coach · ${mode.title}") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Steadiness", style = MaterialTheme.typography.titleSmall)
                    Text(motion.status.label, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(enabled = steadyShot != null || (steadyAllowed && motion.status != Steadiness.UNAVAILABLE &&
                    focusFeedback?.canAuthorizeCapture(SystemClock.elapsedRealtime()) == true),
                    onClick = {
                    if (steadyShot != null) cancelSteadyShot()
                    else if (steadyAllowed && motion.tracker.available) {
                        val now = SystemClock.elapsedRealtime()
                        val focus = focusFeedback?.takeIf { it.canAuthorizeCapture(now) }
                        val active = session
                        if (focus != null && active != null) {
                            operations.clearCaptureMessage()
                            steadyMessage = null
                            steadyShot = SteadyShot(now, active, film, mode, zoom.ratio,
                                exposure?.index, flashState?.mode, timerSeconds, focus.requestId, anchor, autoEditCapture)
                        }
                    }
                }) { Text(if (steadyShot == null) "Auto capture" else "Cancel") }
            }
            Text(when {
                timerSeconds != 0 -> "Turn the timer off to use auto capture."
                manualSubject != null -> "Clear the subject marker to use auto capture."
                else -> "Tap to focus, then arm one photo. Keep the framing steady through the one-second countdown."
            },
                style = MaterialTheme.typography.bodySmall)
            FilmPicker(film, ::chooseCaptureFilm)
            HdrControl(hdrState, ready, !busy && !proState.hasOverrides && pendingShutter == null && steadyShot == null &&
                !assistUpdating && flashState?.updating != true && !aligningReference && !markingSubject) { enabled ->
                operations.clearCaptureMessage()
                session?.setHdrEnabled(enabled)
            }
            if (hdrState.available && proState.hasOverrides) {
                Text("Restore automatic controls to use HDR.", style = MaterialTheme.typography.bodySmall)
            }
            if (assistMode != ExposureAssistMode.MANUAL && !hdrState.active) {
                Text(when {
                    !analysisAvailable -> "Scene analysis unavailable on this lens."
                    !ready -> "Waiting for the camera."
                    suggestion == null -> "Reading the light…"
                    else -> suggestion!!.text
                }, style = MaterialTheme.typography.bodySmall)
                if (assistMode == ExposureAssistMode.GUIDED && suggestedIndex != null) {
                    val ev = suggestedIndex * (exposure?.stepEv ?: 0f)
                    TextButton(enabled = assistAllowed, onClick = { applyExposureAdvice(suggestedIndex) }) {
                        Text("Try ${"%+.1f".format(ev)} EV")
                    }
                }
                if (assistMode == ExposureAssistMode.AUTO) {
                    Text(if (autoArmed) "Checking the light for the next shot."
                        else "The light check restarts after a capture.",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = assistAllowed && !autoArmed, onClick = {
                        stability.clear()
                        suggestion = null
                        autoArmed = true
                        assistMessage = null
                    }) { Text("Recheck light") }
                }
                assistMessage?.let {
                    Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall)
                }
                if (exposure?.supported != true && ready) {
                    Text("This lens does not support exposure compensation.", style = MaterialTheme.typography.bodySmall)
                }
            }
            flashState?.let { state ->
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.mode == CameraFlashMode.TORCH) "Torch" else "Still flash",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    CameraFlashMode.choices(supported = true).forEach { item ->
                        FilterChip(selected = state.mode == item,
                            enabled = ready && !busy && pendingShutter == null && !state.updating && !proUpdating && !manualExposureActive,
                            onClick = { steadyShot = null; session?.setFlashMode(item) }, label = { Text(item.title) })
                    }
                    if (state.updating) Text("Changing…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 10.sp) }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Timer", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                listOf(0, 3, 10).forEach { seconds ->
                    FilterChip(selected = timerSeconds == seconds, enabled = pendingShutter == null && !busy,
                        onClick = {
                            steadyShot = null
                            timerSeconds = seconds
                            cameraPreferences.edit().putInt("shutter_timer_seconds", seconds).apply()
                        }, label = { Text(if (seconds == 0) "Off" else "${seconds}s") })
                }
                Text("Haptics", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Switch(checked = timerHaptics, enabled = pendingShutter == null && !busy, onCheckedChange = {
                    timerHaptics = it
                    cameraPreferences.edit().putBoolean("timer_haptics_enabled", it).apply()
                }, modifier = Modifier.semantics { contentDescription = "Haptic countdown ticks" })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Exposure estimate", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Text("Sampled preview luma · not RAW clipping", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp)
                }
                Switch(checked = diagnosticsEnabled, enabled = analysisAvailable && ready && !busy, onCheckedChange = {
                    diagnosticsEnabled = it
                    cameraPreferences.edit().putBoolean("exposure_diagnostics_enabled", it).apply()
                }, modifier = Modifier.semantics { contentDescription = "Show exposure estimate histogram" })
            }
            if (!analysisAvailable && ready) {
                Text("Preview analysis unavailable on this camera", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CameraFramingMenu(anchor, manualSubject != null, !busy && pendingShutter == null,
                    canMark = ready, selectAnchor = {
                        if (anchor != it && steadyShot != null) cancelSteadyShot()
                        anchor = it
                    }, mark = {
                        cancelReferenceMatch()
                        aligningReference = false
                        steadyShot = null
                        markingSubject = true
                    }, clear = {
                        markingSubject = false
                        manualSubject = null
                    })
                TextButton(enabled = !busy && pendingShutter == null, onClick = { steadyShot = null; cueSettingsOpen = true },
                    modifier = Modifier.semantics { contentDescription = "Composition cues settings" }) {
                    Text("Cues")
                }
                Text("Guide", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                CompositionGuide.entries.forEach { item ->
                    FilterChip(selected = guide == item, onClick = {
                        guide = item
                        cameraPreferences.edit().putString("composition_guide", item.name).apply()
                    }, label = { Text(item.title) })
                }
            }
            if (guide != CompositionGuide.AUTO && guide != CompositionGuide.OFF) {
                val targetLabel = if (anchor == CompositionAnchor.AUTO) mode.title else anchor.title
                Text("Grid only · target uses $targetLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            } else if (guide == CompositionGuide.OFF) {
                Text("Grid off · assistant framing cues remain", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Zoom ${"%.1f".format(zoom.ratio)}×", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp)
                zoom.presets().forEach { preset ->
                    TextButton(enabled = ready && !busy, onClick = { steadyShot = null; session?.setZoomRatio(preset) },
                        modifier = Modifier.semantics { contentDescription = "Zoom to ${preset.toInt()} times" }) {
                        Text("${preset.toInt()}×")
                    }
                }
            }
            exposure?.takeIf { it.supported && !manualExposureActive }?.let { current ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Camera exposure ${if (current.ev >= 0f) "+" else ""}${"%.1f".format(current.ev)} EV",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    TextButton(enabled = current.index != 0 && !busy && !assistUpdating && !proUpdating && pendingShutter == null, onClick = {
                        steadyShot = null
                        selectCameraOperatingMode(CameraOperatingMode.PRO)
                        changeProCompensation(0)
                    }) { Text("Reset") }
                }
                Slider(
                    value = current.index.toFloat(),
                    onValueChange = { value ->
                        steadyShot = null
                        selectCameraOperatingMode(CameraOperatingMode.PRO)
                        changeProCompensation(current.clamp(value.toInt()), updateSlider = true)
                    },
                    valueRange = current.minIndex.toFloat()..current.maxIndex.toFloat(),
                    steps = (current.maxIndex - current.minIndex - 1).coerceAtLeast(0),
                    enabled = !busy && !assistUpdating && !proUpdating && pendingShutter == null,
                    modifier = Modifier.width(120.dp).semantics {
                        contentDescription = "Camera exposure compensation"
                        stateDescription = "${"%.1f".format(current.ev)} EV"
                    }
                )
            }
            if (exposureError) {
                Text("Camera exposure update failed.", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
            }
            TextButton(enabled = ready && !hdrState.active && !busy && pendingShutter == null &&
                !aligningReference && !markingSubject && !proUpdating && proState.settings.focusDiopters == null,
                onClick = { steadyShot = null; session?.focus(.5f, .5f) }) { Text("Focus center") }
            TextButton(modifier = Modifier.semantics {
                stateDescription = if (volumeShutterEnabled) "On" else "Off"
            }, onClick = {
                volumeShutterEnabled = !volumeShutterEnabled
                cameraPreferences.edit().putBoolean("volume_shutter_enabled", volumeShutterEnabled).apply()
            }) {
                Text(if (volumeShutterEnabled) "Volume shutter on" else "Volume shutter off", fontSize = 12.sp)
            }
        }

    }

    val shutterControls: @Composable () -> Unit = {
        CameraShutterBar(
            ready = ready, busy = busy, shutterEnabled = ready && !busy && !assistUpdating && !proUpdating,
            steadyArmed = steadyShot != null, countdown = pendingShutter?.countdown?.secondsRemaining,
            steadyCountdown = steadyShot != null && steadyCountdown,
            canFlip = canFlip, flipEnabled = !busy && pendingShutter == null,
            onOpenLibrary = { steadyShot = null; openLibrary() },
            onShutter = ::requestShutter,
            onFlip = ::flipCamera,
            thumbnail = if (latest == null) null else {
                { PhotoThumbnail(latest, library, Modifier.fillMaxSize(), "Last photo") }
            }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val panelWidth = maxWidth
        val controlsWidth = (panelWidth * .43f).coerceAtMost(280.dp)
        val wideLayout = panelWidth > maxHeight * 1.24f && controlsWidth >= 144.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).widthIn(min = panelWidth).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Aperture", fontSize = 27.sp, fontWeight = FontWeight.Medium,
                    letterSpacing = (-1).sp, maxLines = 1)
                Row {
                    TextButton(enabled = !busy, onClick = {
                        cancelReferenceMatch()
                        steadyShot = null
                        aligningReference = false
                        markingSubject = false
                        referenceDialogOpen = true
                    }) {
                        Text("Reference")
                    }
                    operations.activeFilmRoll?.let { activeRoll ->
                        TextButton(enabled = !busy, onClick = {
                            steadyShot = null
                            rollDialogOpen = true
                        }, modifier = Modifier.semantics {
                            contentDescription = "${activeRoll.name}, ${activeRoll.remaining} of ${activeRoll.capacity} frames remaining, ${activeRoll.film.name}"
                        }) { Text("${activeRoll.remaining}/${activeRoll.capacity}") }
                    }
                    Box {
                        TextButton(enabled = !busy, onClick = { moreMenuOpen = true }) { Text("More") }
                        DropdownMenu(expanded = moreMenuOpen, onDismissRequest = { moreMenuOpen = false }) {
                            DropdownMenuItem(text = { Text(operations.activeFilmRoll?.let { "Film roll · ${it.remaining} left" } ?: "Film roll") }, onClick = {
                                moreMenuOpen = false
                                rollDialogOpen = true
                            })
                            DropdownMenuItem(text = { Text("Diagnostics") }, onClick = {
                                moreMenuOpen = false
                                openDiagnostics()
                            })
                            DropdownMenuItem(text = { Text("Library") }, onClick = {
                                moreMenuOpen = false
                                steadyShot = null
                                openLibrary()
                            })
                        }
                    }
                }
            }
            operations.rollMessage?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (wideLayout) {
                Row(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    viewfinder(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(controlsWidth).fillMaxHeight()) {
                        if (granted) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                        else Spacer(Modifier.weight(1f))
                        shutterControls()
                    }
                }
            } else {
                viewfinder(Modifier.weight(1f).fillMaxWidth())
                if (granted) Column(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(rememberScrollState())) { controls() }
                shutterControls()
            }
        }
    }

    if (granted && coachOpen) {
        val coaching = ShootingCoach.advise(mode, reading, SystemClock.elapsedRealtime(), manualSubject)
        AlertDialog(
            onDismissRequest = { coachOpen = false },
            title = { Text("${mode.title} shooting coach") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Framing", style = MaterialTheme.typography.titleSmall)
                    Text(coaching.lesson.framing)
                    Text("Light", style = MaterialTheme.typography.titleSmall)
                    Text(coaching.lesson.light)
                    Text("Technique", style = MaterialTheme.typography.titleSmall)
                    Text(coaching.lesson.technique)
                    Text("Camera settings", style = MaterialTheme.typography.titleSmall)
                    val now = SystemClock.elapsedRealtime()
                    val measured = previewSettings?.takeIf { it.fresh(now) }
                    val settingsAdvice = SettingsCoach.advise(mode, measured, now)
                    val observed = listOfNotNull(measured?.shutterLabel(),
                        measured?.iso?.let { "ISO $it" })
                    Text(if (observed.isEmpty()) "Live settings unavailable on this camera."
                        else "Preview · ${observed.joinToString(" · ")}")
                    Text(settingsAdvice.shutterTarget)
                    Text(settingsAdvice.isoTip)
                    settingsAdvice.observation?.let { Text(it) }
                    Text("Check the preview and subject motion before choosing a setting.", style = MaterialTheme.typography.bodySmall)
                    coaching.liveTip?.let {
                        Text("Preview observation", style = MaterialTheme.typography.titleSmall)
                        Text(it)
                    }
                    coaching.focus?.let { suggested ->
                        TextButton(enabled = ready && !busy && pendingShutter == null &&
                            !assistUpdating, onClick = {
                            val latestAdvice = ShootingCoach.advise(mode, reading,
                                SystemClock.elapsedRealtime(), manualSubject)
                            val fresh = latestAdvice.focus
                            if (fresh != null && fresh.label == suggested.label &&
                                owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                session?.focus(fresh.point.x, fresh.point.y)
                                coachOpen = false
                            }
                        }) { Text(suggested.label) }
                    }
                    if (coaching.recommendTimer && timerSeconds == 0) {
                        TextButton(enabled = ready && !busy && pendingShutter == null, onClick = {
                            timerSeconds = 3
                            cameraPreferences.edit().putInt("shutter_timer_seconds", 3).apply()
                            coachOpen = false
                        }) { Text("Use 3-second timer") }
                    }
                    Text("Tips are based on the selected mode and available preview measurements, not automatic subject recognition.",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { coachOpen = false }) { Text("Done") } }
        )
    }

    if (referenceDialogOpen) {
        CameraReferenceDialog(reference, ready, dismiss = { referenceDialogOpen = false },
            chooseFromLibrary = openReferenceLibrary) {
            referenceDialogOpen = false
            cancelReferenceMatch()
            aligningReference = true
        }
    }

    if (granted && cueSettingsOpen) CameraCueSettings(
        voiceOn = voiceCues,
        setVoice = {
            voiceCues = it
            cameraPreferences.edit().putBoolean("composition_voice", it).apply()
        },
        hapticsOn = hapticCues,
        setHaptics = {
            hapticCues = it
            cameraPreferences.edit().putBoolean("composition_haptics", it).apply()
        },
        availability = cueAvailability,
        dismiss = { cueSettingsOpen = false }
    )

    LaunchedEffect(captureMessage, busy) {
        if (!busy && captureMessage != null) {
            kotlinx.coroutines.delay(if (captureReview != null) 6_000 else 2_900)
            operations.clearCaptureMessage()
        }
    }
}

internal fun cameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun CameraPrompt(message: String, action: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = Color.White)
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onClick) { Text(action) }
    }
}

@Composable
fun FilmPicker(film: Film, onChange: (Film) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Film.entries.forEach { option ->
            FilterChip(selected = film == option, onClick = { onChange(option) }, label = {
                Text(option.title, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            })
        }
    }
}

internal fun cameraGuideDescription(
    mode: ShootingMode,
    guide: CompositionGuide,
    anchor: CompositionAnchor,
    hasManualSubject: Boolean,
    markingSubject: Boolean
): String {
    val grid = when (guide) {
        CompositionGuide.AUTO -> "Automatic composition guide"
        CompositionGuide.OFF -> "Composition grid off"
        else -> "${guide.title} composition grid"
    }
    val target = when {
        markingSubject -> "Tap the preview to place a subject target"
        hasManualSubject -> "Manual subject target placed"
        anchor == CompositionAnchor.AUTO -> "Automatic subject placement"
        else -> "${anchor.title} subject placement"
    }
    return "Viewfinder composition guidance. ${mode.title} mode, ${mode.framing.title} framing. $grid. $target."
}

@Composable
private fun GuideOverlay(
    scene: Scene?, roll: Float?, mode: ShootingMode, guide: CompositionGuide,
    anchor: CompositionAnchor, manualSubject: ManualSubject?, markingSubject: Boolean, modifier: Modifier
) {
    val framing = mode.framing
    val accent = MaterialTheme.colorScheme.primary
    val manual = markingSubject || manualSubject != null
    Canvas(modifier.semantics {
        contentDescription = cameraGuideDescription(mode, guide, anchor, manualSubject != null, markingSubject)
    }) {
        val white = Color.White.copy(alpha = .37f)
        val center = Offset(size.width / 2, size.height / 2)
        CompositionGuideGeometry.lines(guide, mode).forEach { line ->
            drawLine(white, Offset(line.startX * size.width, line.startY * size.height),
                Offset(line.endX * size.width, line.endY * size.height))
        }
        if (anchor != CompositionAnchor.AUTO || manual) {
            val target = anchor.target(framing)
            val point = Offset(target.x * size.width, target.y * size.height)
            drawCircle(Color.Black.copy(alpha = .65f), 13.dp.toPx(), point,
                style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            drawCircle(accent, 13.dp.toPx(), point, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        } else if (guide != CompositionGuide.OFF && framing != Framing.THIRDS && framing != Framing.HORIZON) {
            val anchor = Offset(size.width * framing.anchorX, size.height * framing.anchorY)
            drawCircle(white, 34.dp.toPx(), anchor, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        Composition.framingPoint(scene, mode, anchor, manualSubject = manual)?.let {
            val point = Offset(it.x * size.width, it.y * size.height)
            drawCircle(Color.Black.copy(alpha = .65f), 8.dp.toPx(), point)
            drawCircle(accent, 5.dp.toPx(), point, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
        }
        if (!manual && mode == ShootingMode.PORTRAIT) scene?.portraitGroup?.let { group ->
            val topLeft = Offset(group.left * size.width, group.top * size.height)
            val region = Size((group.right - group.left) * size.width, (group.bottom - group.top) * size.height)
            drawRect(Color.Black.copy(alpha = .65f), topLeft, region,
                style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            drawRect(accent, topLeft, region, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        manualSubject?.let {
            val half = ManualSubject.HalfExtent
            val corner = Offset((it.center.x - half) * size.width, (it.center.y - half) * size.height)
            val extent = Size(2 * half * size.width, 2 * half * size.height)
            drawRect(Color.Black.copy(alpha = .65f), corner, extent,
                style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
            drawRect(Color.White, corner, extent, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
        if (framing == Framing.HORIZON) drawLine(white, Offset(0f, center.y), Offset(size.width, center.y))
        if (roll != null) {
            val angle = Math.toRadians(roll.toDouble())
            val radius = 28.dp.toPx()
            val delta = Offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
            val origin = if (framing == Framing.HORIZON) center else center.copy(y = size.height * .08f)
            drawLine(Color.Black.copy(alpha = .6f), origin - delta, origin + delta, 4.dp.toPx())
            drawLine(if (abs(roll) < mode.rollTolerance) accent else Color.White, origin - delta, origin + delta, 2.dp.toPx())
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.scaleToVignette(strength: Float) {
    withTransform({ scale(size.width, size.height, pivot = Offset.Zero) }) {
        drawRect(
            Brush.radialGradient(
                0f to Color.Transparent, .43f to Color.Transparent,
                1f to Color.Black.copy(alpha = strength * .86f),
                center = Offset(.5f, .5f), radius = .707f
            ),
            size = Size(1f, 1f)
        )
    }
}

@Composable
private fun deviceRoll(): Float? {
    val context = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    var roll by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(context, owner, view) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var filtered: FloatArray? = null
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val values = filtered ?: event.values.copyOf().also { filtered = it }
                for (axis in 0..2) values[axis] += (event.values[axis] - values[axis]) * .18f
                roll = view.display?.rotation?.let { rotation ->
                    Composition.sensorRoll(values[0], values[1], values[2], rotation)
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (sensor != null) {
                    filtered = null
                    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                }
                Lifecycle.Event.ON_PAUSE -> { manager.unregisterListener(listener); roll = null }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
        }
    }
    return roll
}
