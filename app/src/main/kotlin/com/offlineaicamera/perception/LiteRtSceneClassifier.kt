package com.offlineaicamera.perception

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Optional LiteRT (.tflite) INT8/FP32 scene classifier wrapper.
 * Automatically activates ONLY when `assets/models/scene_classifier_int8.tflite`
 * and `assets/models/scene_labels.txt` are bundled.
 * If absent, the app gracefully stays on the bundled ML Kit + YUV hybrid pipeline.
 */
class LiteRtSceneClassifier(
    context: Context,
    private val modelAssetPath: String = "models/scene_classifier_int8.tflite",
    private val labelsAssetPath: String = "models/scene_labels.txt",
    private val inputSize: Int = 224,
    numThreads: Int = 2
) {
    private var interpreter: Interpreter? = null
    private var labels: List<String> = emptyList()
    private var isQuantizedInput = false

    val isAvailable: Boolean
        get() = interpreter != null && labels.isNotEmpty()

    init {
        runCatching {
            val modelBuffer = loadModelFile(context, modelAssetPath)
            val opts = Interpreter.Options().apply { setNumThreads(numThreads) }
            val interp = Interpreter(modelBuffer, opts)
            val inputTensor = interp.getInputTensor(0)
            isQuantizedInput = inputTensor.dataType() == org.tensorflow.lite.DataType.UINT8
            labels = context.assets.open(labelsAssetPath).bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
            interpreter = interp
            Log.i(TAG, "Loaded optional LiteRT model ($modelAssetPath) with ${labels.size} labels.")
        }.onFailure {
            // Expected when custom .tflite is not bundled; app falls back cleanly.
            Log.i(TAG, "Optional LiteRT model not bundled; using bundled ML Kit hybrid pipeline.")
        }
    }

    fun classify(bitmap: Bitmap): LabelScore? {
        val interp = interpreter ?: return null
        if (labels.isEmpty()) return null

        val resized = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)
        val inputBuffer = if (isQuantizedInput) {
            ByteBuffer.allocateDirect(inputSize * inputSize * 3).order(ByteOrder.nativeOrder())
        } else {
            ByteBuffer.allocateDirect(inputSize * inputSize * 3 * 4).order(ByteOrder.nativeOrder())
        }

        val pixels = IntArray(inputSize * inputSize)
        resized.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        for (px in pixels) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            if (isQuantizedInput) {
                inputBuffer.put(r.toByte())
                inputBuffer.put(g.toByte())
                inputBuffer.put(b.toByte())
            } else {
                inputBuffer.putFloat((r - 127.5f) / 127.5f)
                inputBuffer.putFloat((g - 127.5f) / 127.5f)
                inputBuffer.putFloat((b - 127.5f) / 127.5f)
            }
        }
        inputBuffer.rewind()

        val numClasses = interp.getOutputTensor(0).shape().last()
        var bestIdx = -1
        var bestScore = 0f

        if (interp.getOutputTensor(0).dataType() == org.tensorflow.lite.DataType.UINT8) {
            val out = Array(1) { ByteArray(numClasses) }
            interp.run(inputBuffer, out)
            for (i in 0 until numClasses) {
                val score = (out[0][i].toInt() and 0xFF) / 255f
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }
        } else {
            val out = Array(1) { FloatArray(numClasses) }
            interp.run(inputBuffer, out)
            for (i in 0 until numClasses) {
                val score = out[0][i]
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }
        }

        return if (bestIdx in labels.indices) LabelScore(labels[bestIdx], bestScore) else null
    }

    private fun loadModelFile(context: Context, assetPath: String): MappedByteBuffer {
        val fd = context.assets.openFd(assetPath)
        FileInputStream(fd.fileDescriptor).use { fis ->
            return fis.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
    }

    companion object {
        private const val TAG = "LiteRtSceneClassifier"
    }
}
