package com.aperture.photo.camera

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mediapipe.tasks.core.Delegate
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil

@RunWith(AndroidJUnit4::class)
class SubjectDetectorModelInstrumentationTest {
    @Test fun selectedDetectorLoadsAndRunsOfflineOnTheDeviceRuntime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detector = MediaPipeSubjectDetectionFactory.create(context)
        val bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.GRAY)
            var timestamp = SystemClock.elapsedRealtime()
            val detections = detector.detect(bitmap, timestamp)
            assertNotNull(detections)
            assertTrue("Detector must not recycle a caller-owned bitmap", !bitmap.isRecycled)
            timestamp = maxOf(timestamp + 1L, SystemClock.elapsedRealtime())
            val secondFrameDetections = detector.detect(bitmap, timestamp)
            assertNotNull(secondFrameDetections)
            assertTrue("Caller-owned bitmap must survive repeated video frames", !bitmap.isRecycled)
            assertTrue(detections.size <= SubjectDetectorModel.MaximumResults)
            assertTrue(detector.backendName == Delegate.GPU.name || detector.backendName == Delegate.CPU.name)
            assertTrue(detections.all {
                it.confidence.isFinite() && it.confidence in 0f..1f &&
                    it.left.isFinite() && it.top.isFinite() &&
                    it.right.isFinite() && it.bottom.isFinite()
            })
            Log.i(TAG, "Selected model: ${SubjectDetectorModel.AssetName}; preferred execution backend: ${detector.backendName}")
        } finally {
            detector.close()
            bitmap.recycle()
        }
    }

    /**
     * Produces a repeatable device report so CPU and GPU can be compared on the GT Neo 3.
     * The synthetic input measures model runtime only; real camera/thermal sessions remain a
     * separate physical-device acceptance test.
     */
    @Test fun writesCpuAndGpuBenchmarkForCurrentDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        val power = context.getSystemService(PowerManager::class.java)
        val deviceHeader = buildString {
            appendLine("Aperture subject detector benchmark")
            appendLine("manufacturer=${Build.MANUFACTURER}")
            appendLine("model=${Build.MODEL}")
            appendLine("device=${Build.DEVICE}")
            appendLine("hardware=${Build.HARDWARE}")
            appendLine("android_api=${Build.VERSION.SDK_INT}")
            appendLine("abis=${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("available_processors=${Runtime.getRuntime().availableProcessors()}")
            appendLine("total_ram_mb=${memory.totalMem / (1024L * 1024L)}")
            appendLine("app_memory_class_mb=${context.getSystemService(ActivityManager::class.java)?.memoryClass}")
            appendLine("thermal_status=${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power?.currentThermalStatus else "unavailable"}")
        }

        val reports = mutableListOf(deviceHeader)
        val modelAssetNames = listOf(
            SubjectDetectorModel.Int8AssetName,
            SubjectDetectorModel.Float16AssetName
        )
        val emulator = MediaPipeSubjectDetectionFactory.isEmulator()
        val cpuFailures = mutableListOf<String>()

        modelAssetNames.forEach { modelAssetName ->
            val cpu = benchmark(context, modelAssetName, Delegate.CPU)
            if (cpu == null) cpuFailures += modelAssetName
            reports += cpu?.asReportLine() ?: "$modelAssetName CPU: unavailable"

            if (emulator) {
                reports += "$modelAssetName GPU: skipped on emulator"
            } else {
                val gpu = benchmark(context, modelAssetName, Delegate.GPU)
                reports += gpu?.asReportLine() ?: "$modelAssetName GPU: unavailable"
            }
        }

        val output = reports.joinToString(separator = "\n")
        context.openFileOutput(REPORT_FILE, Context.MODE_PRIVATE)
            .bufferedWriter().use { it.write(output) }
        Log.i(TAG, output)

        assertTrue(
            "CPU benchmarks must succeed for both model assets: ${cpuFailures.joinToString()}",
            cpuFailures.isEmpty()
        )
    }

    private fun benchmark(
        context: Context,
        modelAssetName: String,
        delegate: Delegate
    ): BackendBenchmark? {
        var detector: SubjectObjectDetector? = null
        var bitmap: Bitmap? = null
        return try {
            val initStarted = SystemClock.elapsedRealtimeNanos()
            val activeDetector = MediaPipeSubjectDetectionFactory.createForBenchmark(
                context,
                delegate,
                modelAssetName
            )
            detector = activeDetector
            val initializationMillis = nanosToMillis(SystemClock.elapsedRealtimeNanos() - initStarted)

            val activeBitmap = createBenchmarkBitmap()
            bitmap = activeBitmap
            var timestamp = SystemClock.elapsedRealtime()
            repeat(WARMUP_RUNS) {
                timestamp = maxOf(timestamp + 1L, SystemClock.elapsedRealtime())
                activeDetector.detect(activeBitmap, timestamp)
            }

            val pssBeforeKb = Debug.getPss()
            val processCpuBeforeMs = Process.getElapsedCpuTime()
            val latencies = LongArray(MEASURED_RUNS) {
                timestamp = maxOf(timestamp + 1L, SystemClock.elapsedRealtime())
                val started = SystemClock.elapsedRealtimeNanos()
                activeDetector.detect(activeBitmap, timestamp)
                SystemClock.elapsedRealtimeNanos() - started
            }.sorted()
            val processCpuMillis = Process.getElapsedCpuTime() - processCpuBeforeMs
            val pssDeltaKb = Debug.getPss() - pssBeforeKb
            BackendBenchmark(
                model = modelAssetName,
                backend = activeDetector.backendName,
                initializationMillis = initializationMillis,
                p50Millis = nanosToMillis(latencies[latencies.size / 2]),
                p95Millis = nanosToMillis(latencies[ceil(latencies.size * .95).toInt() - 1]),
                processCpuMillis = processCpuMillis,
                pssDeltaKb = pssDeltaKb,
                samples = latencies.size
            )
        } catch (failure: Exception) {
            Log.w(
                TAG,
                "$modelAssetName ${delegate.name} benchmark unavailable: " +
                    "${failure.javaClass.simpleName}: ${failure.message}"
            )
            null
        } catch (failure: LinkageError) {
            Log.w(
                TAG,
                "$modelAssetName ${delegate.name} benchmark unavailable: " +
                    "${failure.javaClass.simpleName}: ${failure.message}"
            )
            null
        } finally {
            runCatching { detector?.close() }
            bitmap?.recycle()
        }
    }

    private fun createBenchmarkBitmap(): Bitmap {
        val pixels = IntArray(320 * 320) { index ->
            val x = index % 320
            val y = index / 320
            val checker = ((x / 16) + (y / 16)) % 2 == 0
            if (checker) Color.rgb((x * 3) % 256, (y * 2) % 256, (x + y) % 256)
            else Color.rgb((y * 2) % 256, (x + y * 2) % 256, (x * 2) % 256)
        }
        return Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, 320, 0, 0, 320, 320)
        }
    }

    private data class BackendBenchmark(
        val model: String,
        val backend: String,
        val initializationMillis: Double,
        val p50Millis: Double,
        val p95Millis: Double,
        val processCpuMillis: Long,
        val pssDeltaKb: Long,
        val samples: Int
    ) {
        fun asReportLine(): String =
            "$model ($backend): init_ms=$initializationMillis p50_ms=$p50Millis p95_ms=$p95Millis " +
                "process_cpu_ms=$processCpuMillis pss_delta_kb=$pssDeltaKb samples=$samples"
    }

    private companion object {
        const val TAG = "ApertureDeviceBenchmark"
        const val REPORT_FILE = "subject-detector-benchmark.txt"
        const val WARMUP_RUNS = 5
        const val MEASURED_RUNS = 30

        fun nanosToMillis(value: Long): Double = value / 1_000_000.0
    }
}
