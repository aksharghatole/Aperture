package com.aperture.photo.camera

import android.graphics.Paint
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import android.hardware.display.DisplayManager
import android.os.Handler
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.core.UseCaseGroup
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import com.aperture.photo.BuildConfig
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.imaging.Recipe
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
internal class CameraSession(
    private val view: PreviewView,
    private val owner: LifecycleOwner,
    private val onScene: (SceneReading?) -> Unit,
    private val onReady: (ready: Boolean, canFlip: Boolean, hasAnalysis: Boolean) -> Unit,
    private val onZoom: (CameraZoom) -> Unit,
    private val onExposure: (ExposureCompensation?) -> Unit,
    private val onFocus: (FocusFeedback?) -> Unit,
    private val onFlash: (CameraFlashState?) -> Unit,
    private val onError: (String) -> Unit,
    private val onSettings: (PreviewSettings?) -> Unit = {},
    private val onCapabilities: (CameraCapabilities?) -> Unit = {},
    private val onHdrState: (HdrState) -> Unit = {},
    private val onProState: (ProControlState) -> Unit = {},
    private val onProCapture: (ProVerification?) -> Unit = {}
) {
    private val main = ContextCompat.getMainExecutor(view.context)
    private val mainHandler = Handler(view.context.mainLooper)
    private val displays = view.context.getSystemService(DisplayManager::class.java)
    private var boundRotation: Int? = null
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val display = view.display ?: return
            if (display.displayId == displayId && display.rotation != boundRotation) bind()
        }
    }
    private val analyzer = Executors.newSingleThreadExecutor()
    private val semanticWorker = if (SceneModelRollout.Places365Enabled) {
        SceneModelWorker(createRunner = { Places365ModelAssets.createRunner(view.context) })
    } else null
    private val subjectWorker = if (BuildConfig.SUBJECT_DETECTOR_ENABLED) {
        SubjectObjectWorker(createRunner = { SubjectDetectionRuntime.createRunner(view.context) })
    } else null
    private val providerFuture = ProcessCameraProvider.getInstance(view.context)
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var extensions: ExtensionsManager? = null
    private var offeredHdrSelector: CameraSelector? = null
    private var activeHdrSelector: CameraSelector? = null
    private var hdrPreviewReady = false
    private val hdrCaptureGuard = HdrCaptureGuard()
    private val hdrStartupTimeout = Runnable {
        if (activeHdrSelector != null && !hdrPreviewReady &&
            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            bind(null, "HDR preview did not start. Standard camera restored.")
        }
    }
    private var operatingMode = CameraOperatingMode.INTELLIGENT_AUTO
    private var zoomObserver: Observer<ZoomState>? = null
    private var resetExposureOnBind = false
    private var exposureRequestGeneration = 0
    private var flashRequestGeneration = 0
    private var flashMode = CameraFlashMode.OFF
    private var flashUpdating = false
    private var activeCapabilities: CameraCapabilities? = null
    private val sceneFreshness = SceneFreshnessPolicy()
    private val focusFeedback = FocusFeedbackTracker()
    private var preview: Preview? = null
    private var capture: ImageCapture? = null
    private var analysis: ImageAnalysis? = null
    private var referenceFrames: ReferenceFrameSampler? = null
    private var closed = false
    private var canFlip = false
    private var front = false
    val activeLensFacing: Int?
        get() = camera?.let { if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK }
    private var film = Film.CLEAN
    private class ProShot(val settings: ProSettings) {
        var result = ProVerification.UNREPORTED
    }
    private var proShot: ProShot? = null
    private var rebindAfterProPause = false
    private val proControls = ProCameraControls(mainHandler, main, onProState) {
        if (!closed && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            bind()
            onProState(ProControlState(message = "The camera restarted with automatic controls."))
        } else rebindAfterProPause = true
    }
    @Volatile var shootingMode = ShootingMode.STREET
    @Volatile var sceneAssist = false
    @Volatile var portraitDetectionEnabled = false

    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE) invalidateRequestsForPause()
        if (event == Lifecycle.Event.ON_RESUME && rebindAfterProPause) {
            rebindAfterProPause = false
            bind()
        } else if (event == Lifecycle.Event.ON_RESUME && activeHdrSelector != null && !hdrPreviewReady) {
            if (view.previewStreamState.value == PreviewView.StreamState.STREAMING) {
                hdrPreviewReady = true
                applyFilm()
                onReady(true, canFlip, false)
            } else watchHdrStartup()
        }
    }

    private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) bind()
    }

    init {
        owner.lifecycle.addObserver(lifecycleObserver)
        view.addOnLayoutChangeListener(layoutListener)
        displays?.registerDisplayListener(displayListener, Handler(view.context.mainLooper))
        view.previewStreamState.observe(owner) { state ->
            val streaming = state == PreviewView.StreamState.STREAMING && camera != null &&
                (activeHdrSelector == null || owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            if (activeHdrSelector != null) {
                hdrPreviewReady = streaming
                if (streaming) mainHandler.removeCallbacks(hdrStartupTimeout)
            }
            if (streaming) applyFilm() else semanticWorker?.reset()
            onReady(streaming, canFlip, analysis != null)
        }
        providerFuture.addListener({
            if (!closed) {
                try {
                    val available = providerFuture.get()
                    provider = available
                    bind()
                    initializeExtensions(available)
                } catch (_: Exception) {
                    onError("Camera services are unavailable.")
                }
            }
        }, main)
    }

    private fun initializeExtensions(available: ProcessCameraProvider) {
        val future = runCatching { ExtensionsManager.getInstanceAsync(view.context, available) }.getOrNull()
            ?: return
        future.addListener({
            if (!closed) {
                extensions = runCatching { future.get() }.getOrNull()
                reportHdrAvailability()
            }
        }, main)
    }

    private fun reportHdrAvailability(message: String? = null) {
        val active = activeHdrSelector != null
        val manager = extensions
        val cameraId = camera?.cameraInfo?.let { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
        }
        offeredHdrSelector = if (!active && cameraId != null && manager != null) runCatching {
            // Pin the bound camera ID so enabling HDR never silently changes lenses.
            val lens = CameraSelector.Builder().addCameraFilter { infos ->
                infos.filter { Camera2CameraInfo.from(it).cameraId == cameraId }
            }.build()
            if (manager.isExtensionAvailable(lens, ExtensionMode.HDR)) {
                manager.getExtensionEnabledCameraSelector(lens, ExtensionMode.HDR)
            } else null
        }.getOrNull() else null
        onHdrState(HdrState(available = active || offeredHdrSelector != null, active = active, message = message))
    }

    fun setHdrEnabled(enabled: Boolean) {
        if (closed || proControls.state.hasOverrides || enabled == (activeHdrSelector != null) ||
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val selector = if (enabled) offeredHdrSelector ?: return else null
        bind(selector)
    }

    private fun watchHdrStartup() {
        mainHandler.removeCallbacks(hdrStartupTimeout)
        mainHandler.postDelayed(hdrStartupTimeout, 8_000L)
    }

    private fun bind(hdrSelector: CameraSelector? = activeHdrSelector, hdrMessage: String? = null) {
        val available = provider ?: return
        val display = view.display ?: return
        val viewport = view.viewPort ?: return
        if (closed) return
        val rotation = display.rotation
        boundRotation = rotation
        onReady(false, false, false)
        unbind()
        activeHdrSelector = hdrSelector
        try {
            val hasBack = available.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val hasFront = available.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            if (!hasFront && !hasBack) {
                onError("This device has no usable camera.")
                return
            }
            front = hasFront && (front || !hasBack)
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val previewBuilder = Preview.Builder().setTargetRotation(rotation)
            var lastSettingsAt = -1L
            var metadataPreview: Preview? = null
            val captureCallback = object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest,
                    result: TotalCaptureResult) {
                    val now = SystemClock.elapsedRealtime()
                    main.execute {
                        if (closed || preview !== metadataPreview || boundRotation != rotation) return@execute
                        if (isStillRequest(request)) return@execute
                        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@execute
                        if (proControls.state.updating) proControls.observe(result.proReadback())
                        if (lastSettingsAt >= 0 && now - lastSettingsAt < 250L) return@execute
                        lastSettingsAt = now
                        val time = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.takeIf { it > 0 }
                        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)?.takeIf { it > 0 }
                        val distance = result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.takeIf { it.isFinite() && it >= 0f }
                        onSettings(if (time != null || iso != null || distance != null) PreviewSettings(time, iso, now, distance) else null)
                    }
                }
            }
            if (hdrSelector == null) Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(captureCallback)
            val previewUseCase = previewBuilder.build()
            metadataPreview = previewUseCase
            previewUseCase.setSurfaceProvider(view.surfaceProvider)
            val captureBuilder = ImageCapture.Builder().setTargetRotation(rotation)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            if (hdrSelector == null) {
                Camera2Interop.Extender(captureBuilder).setSessionCaptureCallback(
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest,
                            result: TotalCaptureResult) {
                            if (!isStillRequest(request)) return
                            main.execute {
                                if (!closed && preview === metadataPreview && boundRotation == rotation) {
                                    proShot?.takeUnless { it.settings.isAutomatic }?.let { shot ->
                                        shot.result = result.proReadback().compare(shot.settings)
                                    }
                                }
                            }
                        }
                    }
                )
            }
            val captureUseCase = captureBuilder.build()
            preview = previewUseCase
            capture = captureUseCase
            canFlip = hasBack && hasFront
            val group = UseCaseGroup.Builder().setViewPort(viewport)
                .addUseCase(previewUseCase).addUseCase(captureUseCase)
            if (hdrSelector != null) {
                camera = available.bindToLifecycle(owner, hdrSelector, group.build())
                // Limit this session to the extension preview and shutter pipeline.
                publishCapabilities(CameraCapabilities())
                reportHdrAvailability()
                watchHdrStartup()
                return
            }
            val analysisUseCase = ImageAnalysis.Builder().setTargetRotation(rotation)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            val referenceSampler = ReferenceFrameSampler()
            val sceneAnalyzer = FrameAnalyzer(front, { shootingMode }, { sceneAssist },
                { portraitDetectionEnabled }, referenceSampler, semanticWorker,
                { SceneModelRollout.Places365Enabled }, subjectWorker,
                { BuildConfig.SUBJECT_DETECTOR_ENABLED }) { mode, assist, portrait, scene ->
                main.execute {
                    if (!closed && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        analysis === analysisUseCase && mode == shootingMode && assist == sceneAssist &&
                        portrait == portraitDetectionEnabled &&
                        view.display?.rotation == rotation) dispatchScene(scene)
                }
            }
            try {
                camera = available.bindToLifecycle(owner, selector, group.addUseCase(analysisUseCase).build())
                observeZoom()
                analysis = analysisUseCase
                analysisUseCase.setAnalyzer(analyzer, sceneAnalyzer)
                referenceFrames = referenceSampler
            } catch (_: IllegalArgumentException) {
                // Some camera devices only support the preview and still-capture combination.
                available.unbind(previewUseCase, captureUseCase, analysisUseCase)
                analysis = null
                val basicGroup = UseCaseGroup.Builder().setViewPort(viewport)
                    .addUseCase(previewUseCase).addUseCase(captureUseCase).build()
                camera = available.bindToLifecycle(owner, selector, basicGroup)
                observeZoom()
            }
            reportCapabilities(camera)
            reportExposure(camera)
            reportFlash(camera)
            reportHdrAvailability(hdrMessage)
            if (view.previewStreamState.value == PreviewView.StreamState.STREAMING) {
                applyFilm()
                onReady(true, canFlip, analysis != null)
            }
        } catch (_: Exception) {
            unbind()
            if (hdrSelector != null) bind(null, "HDR could not start. Standard camera restored.")
            else onError("The camera could not start. Retry or open the library.")
        }
    }

    private fun isStillRequest(request: CaptureRequest): Boolean = when (request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)) {
        CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE, CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_SNAPSHOT -> true
        else -> false
    }

    fun flip() {
        front = !front
        resetExposureOnBind = true
        bind(null)
    }

    /** Mode changes invalidate callbacks from requests that were issued under the previous mode. */
    fun setOperatingMode(mode: CameraOperatingMode) {
        if (operatingMode == mode) return
        operatingMode = mode
        invalidateExposureRequests()
        if (mode != CameraOperatingMode.PRO) proControls.restoreAutomatic()
        flashRequestGeneration++
        flashUpdating = false
        focusFeedback.clear()
        onFocus(null)
        if (activeHdrSelector != null) return
        val committedFlash = flashMode
        capture?.flashMode = when (committedFlash) {
            CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
            CameraFlashMode.OFF, CameraFlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
        }
        camera?.let { current ->
            runCatching { current.cameraControl.enableTorch(committedFlash == CameraFlashMode.TORCH) }
        }
        onFlash(if (activeCapabilities?.flash == true) CameraFlashState(flashMode) else null)
        dispatchScene(null)
    }

    fun invalidateExposureRequests() {
        exposureRequestGeneration++
    }

    fun setProSettings(settings: ProSettings) {
        if (closed || operatingMode != CameraOperatingMode.PRO || activeHdrSelector != null ||
            proControls.state.updating || flashUpdating || proShot != null ||
            view.previewStreamState.value != PreviewView.StreamState.STREAMING ||
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            activeCapabilities?.pro?.supports(settings) != true ||
            (settings.exposure != null && flashMode != CameraFlashMode.OFF)) return
        if (settings == proControls.state.settings) return
        focusFeedback.clear()
        onFocus(null)
        camera?.let { runCatching { it.cameraControl.cancelFocusAndMetering() } }
        invalidateExposureRequests()
        onProCapture(null)
        proControls.submit(settings)
    }

    private fun invalidateRequestsForPause() {
        semanticWorker?.reset()
        if (proControls.state.hasOverrides) {
            rebindAfterProPause = true
            proControls.detach()
        }
        referenceFrames?.cancel()
        mainHandler.removeCallbacks(hdrStartupTimeout)
        hdrCaptureGuard.invalidate()
        hdrPreviewReady = false
        exposureRequestGeneration++
        flashRequestGeneration++
        flashUpdating = false
        if (activeHdrSelector == null) camera?.cameraControl?.let { control -> runCatching { control.enableTorch(false) } }
        flashMode = CameraFlashMode.OFF
        if (activeHdrSelector == null) capture?.flashMode = ImageCapture.FLASH_MODE_OFF
        focusFeedback.clear()
        onFocus(null)
        if (activeHdrSelector == null) reportFlash(camera)
        dispatchScene(null)
        onSettings(null)
        onReady(false, canFlip, analysis != null)
    }

    suspend fun sampleReferencePreview(): ReferenceRaster? {
        val frames = referenceFrames ?: return null
        if (!canSampleReference()) return null
        val sample = frames.nextFrame()
        return sample.takeIf { referenceFrames === frames && canSampleReference() }
    }

    private fun canSampleReference(): Boolean =
        !closed && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            view.previewStreamState.value == PreviewView.StreamState.STREAMING &&
            view.display?.rotation == boundRotation

    private fun reportExposure(current: Camera?) {
        val state = current?.cameraInfo?.exposureState
        if (state == null) {
            onExposure(null)
            return
        }
        val range = state.exposureCompensationRange
        onExposure(ExposureCompensation(state.exposureCompensationIndex, range.lower, range.upper,
            state.exposureCompensationStep.toFloat()))
        if (resetExposureOnBind) {
            resetExposureOnBind = false
            setExposureCompensationIndex(0, ExposureRequestSource.LENS_REBIND_RESET) { }
        }
    }

    /** Query the active lens after binding; every value is observational and may be absent. */
    private fun reportCapabilities(current: Camera?) {
        if (current == null) {
            publishCapabilities(null)
            return
        }
        val info = current.cameraInfo
        val zoom = info.zoomState.value
        val exposure = info.exposureState
        val exposureRange = CameraExposureRange(
            exposure.exposureCompensationRange.lower,
            exposure.exposureCompensationRange.upper,
            exposure.exposureCompensationStep.toFloat()
        )
        val zoomRange = zoom?.let { CameraZoomRange(it.minZoomRatio, it.maxZoomRatio) }
        val camera2Info = runCatching { Camera2CameraInfo.from(info) }.getOrNull()
        // CameraX may report successful focus when the device cannot trigger AF_AUTO.
        val autofocusModeAvailable = runCatching {
            camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                ?.contains(CameraMetadata.CONTROL_AF_MODE_AUTO) == true
        }.getOrDefault(false)
        val metering = MeteringSupport.probeCenter(autofocusModeAvailable, info::isFocusMeteringSupported)
        val requestCapabilities = camera2Info?.let { cameraInfo ->
            runCatching {
                cameraInfo.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            }.getOrNull()
        }
        val awbModes = camera2Info?.let { cameraInfo ->
            runCatching {
                cameraInfo.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
                    ?.map(::whiteBalanceModeName)
                    .orEmpty()
            }.getOrDefault(emptyList())
        }.orEmpty()
        val advanced = runCatching {
            val manager = view.context.getSystemService(CameraManager::class.java)
            val characteristics = camera2Info?.cameraId?.let { manager?.getCameraCharacteristics(it) }
            if (characteristics == null) ProCapabilities() else {
                val result = readProCapabilities(characteristics)
                proControls.attach(Camera2CameraControl.from(current.cameraControl))
                result
            }
        }.getOrDefault(ProCapabilities())
        publishCapabilities(CameraCapabilities(
            frameAnalysis = analysis != null,
            exposureCompensation = exposureRange.supported,
            autofocusMetering = metering.autofocus,
            autoExposureMetering = metering.autoExposure,
            flash = runCatching { info.hasFlashUnit() }.getOrDefault(false),
            zoom = zoomRange?.supported ?: false,
            exposureRange = exposureRange,
            zoomRange = zoomRange,
            manualSensorReported = requestCapabilities?.contains(
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
            rawSensorReported = requestCapabilities?.contains(
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW),
            rawOutputSizes = if (requestCapabilities?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true) {
                runCatching {
                    normalizeRawSizes(camera2Info?.getCameraCharacteristic(
                        CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                        ?.getOutputSizes(android.graphics.ImageFormat.RAW_SENSOR)
                        ?.map { RawOutputSize(it.width, it.height) }.orEmpty())
                }.getOrDefault(emptyList())
            } else emptyList(),
            whiteBalanceModes = awbModes,
            pro = advanced
        ))
    }

    private fun publishCapabilities(snapshot: CameraCapabilities?) {
        activeCapabilities = snapshot
        onCapabilities(snapshot)
    }

    /** Scene readings expire even if the camera stops delivering frames without a lifecycle pause. */
    private fun dispatchScene(reading: SceneReading?) {
        val now = SystemClock.elapsedRealtime()
        if (reading == null) {
            sceneFreshness.clear()
            exposureRequestGeneration++
            onScene(null)
            return
        }
        val token = sceneFreshness.offer(reading, now)
        if (token == null) {
            exposureRequestGeneration++
            onScene(null)
            return
        }
        val fresh = SceneReading.accept(reading, now) ?: return
        onScene(fresh)
        val delay = (fresh.sampledAtMillis + SceneReading.MaxAgeMillis - now).coerceAtLeast(0L)
        mainHandler.postDelayed({
            if (!closed && sceneFreshness.expire(token, SystemClock.elapsedRealtime()) &&
                owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                exposureRequestGeneration++
                onScene(null)
            }
        }, delay)
    }

    private fun whiteBalanceModeName(mode: Int): String = when (mode) {
        CameraMetadata.CONTROL_AWB_MODE_OFF -> "off"
        CameraMetadata.CONTROL_AWB_MODE_AUTO -> "auto"
        CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT -> "incandescent"
        CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT -> "fluorescent"
        CameraMetadata.CONTROL_AWB_MODE_WARM_FLUORESCENT -> "warm fluorescent"
        CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT -> "daylight"
        CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "cloudy daylight"
        CameraMetadata.CONTROL_AWB_MODE_TWILIGHT -> "twilight"
        CameraMetadata.CONTROL_AWB_MODE_SHADE -> "shade"
        else -> "mode $mode"
    }

    fun setExposureCompensationIndex(
        index: Int,
        source: ExposureRequestSource,
        autoCorrectionArmed: Boolean = false,
        completed: (Boolean) -> Unit
    ) {
        val current = camera
        val state = current?.cameraInfo?.exposureState
        val supported = activeCapabilities?.exposureCompensation == true && state?.let {
            val range = it.exposureCompensationRange
            range.lower < range.upper && it.exposureCompensationStep.toFloat().let { step -> step > 0f && step.isFinite() }
        } == true
        if (closed || current == null || state == null ||
            !CameraControlPolicy.allowsExposureChange(
                operatingMode,
                supported,
                autoCorrectionArmed,
                source,
                proExposureOverrideActive = proControls.state.settings.exposure != null,
                proRequestPending = proControls.state.updating
            )) {
            completed(false)
            return
        }
        val range = state.exposureCompensationRange
        val target = index.coerceIn(range.lower, range.upper)
        val generation = ++exposureRequestGeneration
        val future = try {
            current.cameraControl.setExposureCompensationIndex(target)
        } catch (_: Exception) {
            completed(false)
            return
        }
        future.addListener({
            val success = runCatching { future.get() == target }.getOrDefault(false)
            val currentRequest = generation == exposureRequestGeneration && camera === current &&
                owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (currentRequest) reportExposure(current)
            completed(success && currentRequest)
        }, main)
    }

    private fun observeZoom() {
        val current = camera ?: return
        val observer = Observer<ZoomState> { state ->
            if (!closed && camera === current && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                val range = CameraZoomRange(state.minZoomRatio, state.maxZoomRatio)
                activeCapabilities?.let { publishCapabilities(it.withObservedZoomRange(range)) }
                onZoom(CameraZoom(state.zoomRatio, state.minZoomRatio, state.maxZoomRatio))
            }
        }
        zoomObserver = observer
        current.cameraInfo.zoomState.observe(owner, observer)
    }

    fun zoomBy(scale: Float) {
        if (!CameraControlPolicy.allowsZoom(activeCapabilities)) return
        val current = camera ?: return
        val state = current.cameraInfo.zoomState.value ?: return
        val target = CameraZoom(state.zoomRatio, state.minZoomRatio, state.maxZoomRatio).request(state.zoomRatio * scale) ?: return
        current.cameraControl.setZoomRatio(target)
    }

    fun setZoomRatio(ratio: Float) {
        if (!CameraControlPolicy.allowsZoom(activeCapabilities)) return
        val current = camera ?: return
        val state = current.cameraInfo.zoomState.value ?: return
        val target = CameraZoom(state.zoomRatio, state.minZoomRatio, state.maxZoomRatio).request(ratio) ?: return
        current.cameraControl.setZoomRatio(target)
    }

    fun focus(x: Float, y: Float) {
        val cameraReady = !closed &&
            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            view.previewStreamState.value == PreviewView.StreamState.STREAMING &&
            camera != null
        val manualFocusActive = proControls.state.settings.focusDiopters != null
        val capabilities = activeCapabilities
        if (!CameraControlPolicy.allowsTapFocus(
                capabilities, cameraReady, proControls.state.updating, manualFocusActive
            )) {
            focusFeedback.clear()
            onFocus(null)
            return
        }
        val current = camera
        if (current == null || view.width <= 0 || view.height <= 0) {
            focusFeedback.clear()
            onFocus(null)
            return
        }
        val targetX = x.coerceIn(0f, 1f)
        val targetY = y.coerceIn(0f, 1f)
        val point = view.meteringPointFactory.createPoint(targetX * view.width, targetY * view.height)
        val afAction = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
            .setAutoCancelDuration(FocusFeedback.CameraLockMillis, TimeUnit.MILLISECONDS)
            .build()
        val aeAction = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AE).build()
        val autofocusSupported = capabilities?.autofocusMetering == true && runCatching {
            current.cameraInfo.isFocusMeteringSupported(afAction)
        }.getOrDefault(false)
        val exposureMeteringSupported = proControls.state.settings.exposure == null && capabilities?.autoExposureMetering == true && runCatching {
            current.cameraInfo.isFocusMeteringSupported(aeAction)
        }.getOrDefault(false)
        val requested = focusFeedback.request(targetX, targetY, autofocusSupported, exposureMeteringSupported,
            SystemClock.elapsedRealtime())
        onFocus(requested)
        if (!autofocusSupported && !exposureMeteringSupported) return
        try {
            val action = if (autofocusSupported) afAction else aeAction
            val future = current.cameraControl.startFocusAndMetering(action)
            future.addListener({
                val result = runCatching {
                    val meteringResult = future.get()
                    if (autofocusSupported) meteringResult.isFocusSuccessful else true
                }.getOrDefault(false)
                focusFeedback.complete(requested.requestId, result, SystemClock.elapsedRealtime())?.let(onFocus)
            }, main)
        } catch (_: Exception) {
            focusFeedback.complete(requested.requestId, false, SystemClock.elapsedRealtime())?.let(onFocus)
        }
    }

    private fun reportFlash(current: Camera?) {
        if (current?.cameraInfo?.hasFlashUnit() == true) onFlash(CameraFlashState(flashMode))
        else {
            flashMode = CameraFlashMode.OFF
            onFlash(null)
        }
    }

    fun setFlashMode(target: CameraFlashMode) {
        val current = camera
        val imageCapture = capture
        if (proControls.state.updating || proControls.state.settings.exposure != null) return
        if (closed || current == null || imageCapture == null || !CameraControlPolicy.allowsFlash(activeCapabilities)) {
            onFlash(null)
            return
        }
        val generation = ++flashRequestGeneration
        val future = try {
            current.cameraControl.enableTorch(target == CameraFlashMode.TORCH)
        } catch (_: Exception) {
            onFlash(CameraFlashState(flashMode, error = "Flash control failed. Try another mode."))
            return
        }
        flashUpdating = true
        onFlash(CameraFlashState(flashMode, updating = true))
        future.addListener({
            val succeeded = runCatching { future.get(); true }.getOrDefault(false)
            if (generation != flashRequestGeneration || camera !== current) return@addListener
            flashUpdating = false
            if (!succeeded) {
                onFlash(CameraFlashState(flashMode, error = "Flash control failed. Try another mode."))
                return@addListener
            }
            imageCapture.flashMode = when (target) {
                CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
                CameraFlashMode.OFF, CameraFlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
            }
            flashMode = target
            onFlash(CameraFlashState(target))
        }, main)
    }

    fun setFilm(value: Film) {
        if (film == value) return
        film = value
        applyFilm()
    }

    private fun applyFilm() {
        val texture = findTexture(view) ?: return
        texture.setLayerPaint(Paint().apply {
            if (film != Film.CLEAN) colorFilter = PhotoRenderer.colorFilter(Recipe(film))
        })
    }

    private fun findTexture(view: View): TextureView? {
        if (view is TextureView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findTexture(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    fun takePhoto(file: File, completed: (Boolean) -> Unit) {
        val imageCapture = capture
        val hdr = activeHdrSelector != null
        val hdrToken = if (hdr) hdrCaptureGuard.start(hdrPreviewReady,
            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) else null
        if (imageCapture == null || proShot != null || proControls.state.updating || (hdr && hdrToken == null)) {
            completed(false)
            return
        }
        val shot = ProShot(proControls.state.settings)
        proShot = shot
        onProCapture(null)
        try {
            // The main executor remains available if the screen closes during a capture.
            val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = front }
            val output = ImageCapture.OutputFileOptions.Builder(file).setMetadata(metadata).build()
            imageCapture.takePicture(output, main, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (proShot === shot) {
                        proShot = null
                        if (!shot.settings.isAutomatic) {
                            onProCapture(shot.result)
                            if (shot.result == ProVerification.DIFFERENT) proControls.restoreAutomatic()
                        }
                    }
                    completed(hdrToken == null || (hdrCaptureGuard.accepts(hdrToken) && capture === imageCapture))
                }
                override fun onError(exception: ImageCaptureException) {
                    if (proShot === shot) proShot = null
                    completed(false)
                }
            })
        } catch (_: Exception) {
            if (proShot === shot) proShot = null
            completed(false)
        }
    }

    fun takeSteadyPhoto(
        file: File, reading: SceneReading, mode: ShootingMode, focusRequestId: Int, zoomRatio: Float,
        completed: (Boolean) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        val currentZoom = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
        if (closed || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            activeCapabilities?.frameAnalysis != true || shootingMode != mode ||
            view.display?.rotation != boundRotation || currentZoom != zoomRatio ||
            view.previewStreamState.value != PreviewView.StreamState.STREAMING ||
            reading.scene.previewMotion?.quietEnoughForCapture != true ||
            !sceneFreshness.isCurrent(reading, now) || !focusFeedback.canAuthorizeCapture(focusRequestId, now)) {
            completed(false)
            return
        }
        takePhoto(file, completed)
    }

    private fun unbind() {
        semanticWorker?.reset()
        subjectWorker?.reset()
        proControls.detach()
        proShot = null
        onProCapture(null)
        referenceFrames?.cancel()
        referenceFrames = null
        mainHandler.removeCallbacks(hdrStartupTimeout)
        hdrCaptureGuard.invalidate()
        hdrPreviewReady = false
        flashRequestGeneration++
        flashUpdating = false
        if (activeHdrSelector == null) camera?.cameraControl?.let { control -> runCatching { control.enableTorch(false) } }
        activeHdrSelector = null
        offeredHdrSelector = null
        onHdrState(HdrState())
        flashMode = CameraFlashMode.OFF
        onFlash(null)
        focusFeedback.clear()
        onFocus(null)
        exposureRequestGeneration++
        camera?.cameraInfo?.zoomState?.let { state -> zoomObserver?.let(state::removeObserver) }
        zoomObserver = null
        onExposure(null)
        onSettings(null)
        publishCapabilities(null)
        dispatchScene(null)
        analysis?.clearAnalyzer()
        listOfNotNull(preview, capture, analysis).takeIf { it.isNotEmpty() }?.let {
            provider?.unbind(*it.toTypedArray())
        }
        preview = null
        analysis = null
        camera = null
        capture = null
        onZoom(CameraZoom())
    }

    fun close() {
        closed = true
        semanticWorker?.close()
        subjectWorker?.close()
        displays?.unregisterDisplayListener(displayListener)
        view.removeOnLayoutChangeListener(layoutListener)
        view.previewStreamState.removeObservers(owner)
        owner.lifecycle.removeObserver(lifecycleObserver)
        unbind()
        analyzer.shutdown()
    }
}
