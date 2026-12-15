package com.example.queuelens.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.sqrt

class CounterEmbedderHelper(
    private val context: Context,
    private val modelName: String = "MobileNetV3-Small-F32.tflite"
) {
    private var interpreter: Interpreter? = null

    private fun loadModel(): Interpreter {
        val buffer = context.assets.openFd(modelName).use { asset ->
            FileInputStream(asset.fileDescriptor).use { input ->
                input.channel.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.declaredLength)
            }
        }
        val model = Interpreter(buffer, Interpreter.Options().apply { setNumThreads(2) })
        try {
            check(model.inputTensorCount == 1 && model.outputTensorCount == 1)
            val input = model.getInputTensor(0)
            val output = model.getOutputTensor(0)
            check(
                input.dataType() == DataType.FLOAT32 &&
                    input.shape().contentEquals(intArrayOf(1, INPUT_SIZE, INPUT_SIZE, 3))
            ) {
                "Expected a Float32 RGB input of shape [1, 224, 224, 3]"
            }
            check(
                output.dataType() == DataType.FLOAT32 &&
                    output.shape().contentEquals(intArrayOf(1, EMBEDDING_SIZE))
            ) {
                "Expected a Float32 output of shape [1, 1024]"
            }
            return model
        } catch (error: RuntimeException) {
            model.close()
            throw error
        }
    }

    fun extractEmbedding(bitmap: Bitmap, rotationDegrees: Int = 0): List<Float>? {
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            val model = interpreter ?: loadModel().also { interpreter = it }
            val input = counterRgbInput(readPixels(bitmap, rotationDegrees))
            val output = Array(1) { FloatArray(EMBEDDING_SIZE) }
            model.run(input, output)
            normalizeCounterEmbedding(output[0])?.also { embedding ->
                val norm = sqrt(embedding.sumOf { it.toDouble() * it })
                val elapsedMs = SystemClock.elapsedRealtime() - startedAt
                Log.d(TAG, "MobileNetV3-Small: dimensions=${embedding.size}, L2=$norm, elapsedMs=$elapsedMs")
            }
        } catch (error: Exception) {
            Log.w(TAG, "Không thể tạo embedding MobileNetV3-Small", error)
            null
        }
    }

    private fun readPixels(bitmap: Bitmap, rotationDegrees: Int): IntArray {
        val upright = if (rotationDegrees == 0) {
            bitmap
        } else {
            val rotation = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, rotation, true)
        }
        try {
            val resized = Bitmap.createScaledBitmap(upright, INPUT_SIZE, INPUT_SIZE, true)
            return try {
                IntArray(INPUT_SIZE * INPUT_SIZE).also { pixels ->
                    resized.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
                }
            } finally {
                if (resized !== upright) resized.recycle()
            }
        } finally {
            if (upright !== bitmap) upright.recycle()
        }
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}

private const val TAG = "QueueLensEmbedder"
private const val INPUT_SIZE = 224
private const val EMBEDDING_SIZE = 1024

internal fun counterRgbInput(pixels: IntArray): ByteBuffer =
    ByteBuffer.allocateDirect(pixels.size * 3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
        // The asset expects [0, 1] and applies its own conversion to [-1, 1].
        for (pixel in pixels) {
            putFloat(((pixel shr 16) and 0xFF) / 255f)
            putFloat(((pixel shr 8) and 0xFF) / 255f)
            putFloat((pixel and 0xFF) / 255f)
        }
        rewind()
    }

internal fun normalizeCounterEmbedding(values: FloatArray): List<Float>? {
    if (values.size != EMBEDDING_SIZE) return null
    val norm = sqrt(values.sumOf { it.toDouble() * it })
    if (!norm.isFinite() || norm == 0.0) return null
    return values.map { (it / norm).toFloat() }
}
