package com.aperture.photo.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.os.Handler
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import java.util.concurrent.Executor

private val whiteBalanceModes = mapOf(
    ProWhiteBalance.INCANDESCENT to CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
    ProWhiteBalance.FLUORESCENT to CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
    ProWhiteBalance.WARM_FLUORESCENT to CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT,
    ProWhiteBalance.DAYLIGHT to CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
    ProWhiteBalance.CLOUDY to CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
    ProWhiteBalance.TWILIGHT to CaptureRequest.CONTROL_AWB_MODE_TWILIGHT,
    ProWhiteBalance.SHADE to CaptureRequest.CONTROL_AWB_MODE_SHADE
)

internal fun readProCapabilities(info: CameraCharacteristics): ProCapabilities {
    val request = info.availableCaptureRequestKeys.orEmpty()
    val result = info.availableCaptureResultKeys.orEmpty()
    val sensors = info.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
    val exposure = if (sensors?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true &&
        info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.contains(CaptureRequest.CONTROL_AE_MODE_OFF) == true &&
        request.containsAll(listOf(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.SENSOR_EXPOSURE_TIME,
            CaptureRequest.SENSOR_SENSITIVITY, CaptureRequest.SENSOR_FRAME_DURATION)) &&
        result.containsAll(listOf(CaptureResult.CONTROL_AE_MODE, CaptureResult.SENSOR_EXPOSURE_TIME, CaptureResult.SENSOR_SENSITIVITY))) {
        val iso = info.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { it.lower..it.upper }
        val shutter = info.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let { it.lower..it.upper }
        ManualExposureRange.fromSensor(iso, shutter, info.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION))
    } else null
    val whiteBalance = if (CaptureRequest.CONTROL_AWB_MODE in request && CaptureResult.CONTROL_AWB_MODE in result) {
        val modes = info.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
        whiteBalanceModes.filterValues { modes?.contains(it) == true }.keys.toList()
    } else emptyList()
    val focus = if (info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.contains(CaptureRequest.CONTROL_AF_MODE_OFF) == true &&
        request.containsAll(listOf(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.LENS_FOCUS_DISTANCE)) &&
        result.containsAll(listOf(CaptureResult.CONTROL_AF_MODE, CaptureResult.LENS_FOCUS_DISTANCE))) {
        info.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)?.takeIf { it.isFinite() && it > 0f }
    } else null
    return ProCapabilities(exposure, whiteBalance, focus)
}

internal fun CaptureResult.proReadback(): ProReadback {
    val balance = get(CaptureResult.CONTROL_AWB_MODE)
    return ProReadback(get(CaptureResult.SENSOR_SENSITIVITY), get(CaptureResult.SENSOR_EXPOSURE_TIME),
        get(CaptureResult.CONTROL_AE_MODE)?.let { it != CaptureRequest.CONTROL_AE_MODE_OFF },
        whiteBalanceModes.entries.firstOrNull { it.value == balance }?.key, balance != null,
        get(CaptureResult.LENS_FOCUS_DISTANCE),
        get(CaptureResult.CONTROL_AF_MODE)?.let { it == CaptureRequest.CONTROL_AF_MODE_OFF })
}

/** Owns the Camera2 request overrides for the current CameraX binding. Called on the main thread. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
internal class ProCameraControls(
    private val handler: Handler, private val main: Executor,
    private val onState: (ProControlState) -> Unit, private val recoverCamera: () -> Unit
) {
    private var control: Camera2CameraControl? = null
    private val requests = ProRequestTracker()
    private var timeout: Runnable? = null
    var state = ProControlState()
        private set

    fun attach(control: Camera2CameraControl) { this.control = control }

    fun detach() {
        if (state.hasOverrides) runCatching { control?.clearCaptureRequestOptions() }
        control = null
        requests.clear()
        cancelTimeout()
        publish(ProControlState())
    }

    fun restoreAutomatic() {
        if (state.hasOverrides) submit(ProSettings())
    }

    fun observe(readback: ProReadback) {
        val applied = requests.observed(readback) ?: return
        cancelTimeout()
        publish(ProControlState(applied, message = state.message))
    }

    fun submit(settings: ProSettings, message: String? = null) {
        val cameraControl = control ?: return
        cancelTimeout()
        val request = requests.begin(settings)
        publish(state.copy(pending = settings, message = message))
        val future = runCatching {
            if (settings.isAutomatic) cameraControl.clearCaptureRequestOptions()
            else cameraControl.setCaptureRequestOptions(options(settings))
        }.getOrElse {
            failed(request)
            return
        }
        val guard = Runnable { failed(request) }
        timeout = guard
        handler.postDelayed(guard, 2_500L + (settings.exposure?.shutterNanos ?: 0L) / 1_000_000L)
        future.addListener({
            if (requests.current !== request) return@addListener
            if (runCatching { future.get() }.isFailure) failed(request)
            else requests.submitted(request)?.let { applied ->
                cancelTimeout()
                publish(ProControlState(applied, message = message))
            }
        }, main)
    }

    private fun options(settings: ProSettings): CaptureRequestOptions = CaptureRequestOptions.Builder().apply {
        settings.exposure?.let { exposure ->
            setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, exposure.iso)
            setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposure.shutterNanos)
            setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION,
                maxOf(ManualExposureRange.PreviewFrameNanos, exposure.shutterNanos))
        }
        settings.whiteBalance?.let { balance ->
            setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, whiteBalanceModes.getValue(balance))
        }
        settings.focusDiopters?.let { distance ->
            setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, distance)
        }
    }.build()

    private fun failed(request: ProRequestTracker.Request) {
        if (requests.current !== request) return
        if (request.settings.isAutomatic) recoverCamera()
        else submit(ProSettings(), "The camera could not confirm those settings. Restoring automatic controls.")
    }

    private fun cancelTimeout() {
        timeout?.let(handler::removeCallbacks)
        timeout = null
    }

    private fun publish(next: ProControlState) {
        state = next
        onState(next)
    }
}
