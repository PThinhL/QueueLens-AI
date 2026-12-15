package com.example.queuelens.app.ml

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.sqrt

class CounterEmbedderHelper(
    private val context: Context,
    private val modelName: String = "counter_mobilenet_v3.tflite"
) {
    private var interpreter: Interpreter? = null
    private var inputWidth: Int = 224
    private var inputHeight: Int = 224
    private var inputDataType: DataType = DataType.FLOAT32

    init {
        tryLoadModel()
    }

    private fun tryLoadModel() {
        try {
            val afd = context.applicationContext.assets.openFd(modelName)
            val buffer = FileInputStream(afd.fileDescriptor).use { input ->
                input.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
            val tflite = Interpreter(buffer, Interpreter.Options().apply { setNumThreads(2) })
            val shape = tflite.getInputTensor(0).shape()
            if (shape.size >= 4) {
                inputHeight = shape[1]
                inputWidth = shape[2]
            }
            inputDataType = tflite.getInputTensor(0).dataType()
            interpreter = tflite
        } catch (_: Exception) {
            interpreter = null
        }
    }

    fun isAvailable(): Boolean = interpreter != null

    fun extractEmbedding(bitmap: Bitmap): List<Float>? {
        val tflite = interpreter ?: return null
        val resized = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
        val pixelCount = inputWidth * inputHeight
        val pixels = IntArray(pixelCount)
        resized.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
        if (resized !== bitmap) resized.recycle()

        val inputBuffer = if (inputDataType == DataType.UINT8) {
            ByteBuffer.allocateDirect(pixelCount * 3).order(ByteOrder.nativeOrder()).apply {
                for (p in pixels) {
                    put(((p shr 16) and 0xFF).toByte())
                    put(((p shr 8) and 0xFF).toByte())
                    put((p and 0xFF).toByte())
                }
                rewind()
            }
        } else {
            ByteBuffer.allocateDirect(pixelCount * 3 * 4).order(ByteOrder.nativeOrder()).apply {
                for (p in pixels) {
                    putFloat((((p shr 16) and 0xFF) - 127.5f) / 127.5f)
                    putFloat((((p shr 8) and 0xFF) - 127.5f) / 127.5f)
                    putFloat(((p and 0xFF) - 127.5f) / 127.5f)
                }
                rewind()
            }
        }

        val outTensor = tflite.getOutputTensor(0)
        val outBuffer = ByteBuffer.allocateDirect(outTensor.numBytes()).order(ByteOrder.nativeOrder())
        tflite.run(inputBuffer, outBuffer)
        outBuffer.rewind()

        val floatBuf = outBuffer.asFloatBuffer()
        val raw = FloatArray(floatBuf.remaining()).also { floatBuf.get(it) }

        var normSq = 0f
        for (v in raw) normSq += v * v
        val norm = sqrt(normSq)
        return if (norm > 0f) raw.map { it / norm } else raw.toList()
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}