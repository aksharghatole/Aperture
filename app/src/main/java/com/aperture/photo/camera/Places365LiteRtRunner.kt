package com.aperture.photo.camera

import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * CPU-only LiteRT runner for the pinned Places365 float32 artifact.
 *
 * The caller owns image conversion and must supply a direct, native-order FLOAT32 buffer
 * matching the model's input tensor. This keeps model-specific resize/normalization out of
 * camera analysis until the exact exported artifact's preprocessing contract is verified.
 *
 * Construct, invoke, and close this runner on a dedicated background executor, never the UI
 * thread. Calls are serialized because Interpreter instances are not thread-safe.
 */
internal class Places365LiteRtRunner(
    modelBuffer: ByteBuffer,
    private val labels: List<String>,
    private val threads: Int = 2
) : AutoCloseable {
    private val interpreter: Interpreter

    init {
        require(threads in 1..4)
        require(labels.size == SceneModelRollout.Places365ClassCount)
        require(labels.none { it.isBlank() })
        val model = modelBuffer.duplicate().order(ByteOrder.nativeOrder())
        require(model.isDirect) { "LiteRT model buffer must be direct." }
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(threads).setUseXNNPACK(true))
        val input = interpreter.getInputTensor(0)
        val output = interpreter.getOutputTensor(0)
        require(input.dataType() == org.tensorflow.lite.DataType.FLOAT32) {
            "Places365 input must be FLOAT32."
        }
        require(input.shape().contentEquals(intArrayOf(1, 224, 224, 3))) {
            "Unexpected Places365 input shape: ${input.shape().contentToString()}"
        }
        require(output.dataType() == org.tensorflow.lite.DataType.FLOAT32) {
            "Places365 output must be FLOAT32."
        }
        require(output.numElements() == labels.size) {
            "Places365 output count does not match the pinned label list."
        }
    }

    @Synchronized
    fun predict(input: ByteBuffer, sampledAtMillis: Long): SceneModelPrediction? {
        require(sampledAtMillis >= 0L)
        val expectedBytes = 1 * 224 * 224 * 3 * Float.SIZE_BYTES
        require(input.isDirect && input.remaining() == expectedBytes) {
            "Input must be a direct FLOAT32 NHWC 224x224 RGB tensor."
        }
        val nativeInput = input.duplicate().order(ByteOrder.nativeOrder())
        val output = ByteBuffer.allocateDirect(labels.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        interpreter.run(nativeInput, output)
        output.rewind()
        val scores = FloatArray(labels.size)
        output.asFloatBuffer().get(scores)
        return Places365OutputDecoder.decode(labels, scores, sampledAtMillis)
    }

    @Synchronized
    override fun close() {
        interpreter.close()
    }
}
