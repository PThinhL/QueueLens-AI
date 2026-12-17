package com.example.queuelens.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import com.example.queuelens.app.BuildConfig
import com.example.queuelens.app.utils.Constants
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class PeopleDetectorHelper(
    private val context: Context,
    private var modelName: String = Constants.MODEL_FILE_NAME,
    private var scoreThreshold: Float = Constants.CONFIDENCE_THRESHOLD,
    private var maxResults: Int = Constants.MAX_DETECTION_RESULTS
) {
    private var interpreter: Interpreter? = null
    private var inputWidth: Int = 448
    private var inputHeight: Int = 448
    private var inputDataType: DataType = DataType.UINT8

    // Bảng anchor [ay, ax, ah, aw] tính trước cho EfficientDet-Lite2 (37.629 anchors)
    private var anchors: FloatArray = FloatArray(0)

    private var frameCounter = 0
    private val latencySamplesMs = ArrayList<Long>(64)

    private var hasReportedInitError = false
    var lastInitError: String? = null
        private set

    var onError: ((String) -> Unit)? = null

    init {
        setupObjectDetector()
    }

    @Synchronized
    fun setupObjectDetector() {
        close()
        lastInitError = null
        hasReportedInitError = false
        frameCounter = 0
        latencySamplesMs.clear()

        try {
            val modelBuffer = loadModelBuffer(modelName)
            val options = Interpreter.Options().apply {
                setNumThreads(4)
                setUseXNNPACK(true)
            }
            val tflite = Interpreter(modelBuffer, options)

            val inputTensor = tflite.getInputTensor(0)
            val shape = inputTensor.shape() // [1, 448, 448, 3]
            if (shape.size >= 4) {
                inputHeight = shape[1]
                inputWidth = shape[2]
            }
            inputDataType = inputTensor.dataType()
            anchors = buildEfficientDetAnchors(inputHeight, inputWidth)
            interpreter = tflite

            logTensorStructure(tflite)
        } catch (e: Exception) {
            interpreter = null
            val msg = "Lỗi nạp $modelName: ${e.message ?: e.javaClass.simpleName}"
            lastInitError = msg
            Log.e(TAG, msg, e)
            onError?.invoke(msg)
        }
    }

    @Synchronized
    fun setScoreThreshold(newThreshold: Float) {
        scoreThreshold = newThreshold.coerceIn(0.05f, 0.95f)
        Log.i(TAG, "Đã cập nhật scoreThreshold = $scoreThreshold")
    }

    fun getScoreThreshold(): Float = scoreThreshold

    fun updateModelConfig(newModelName: String, newThreshold: Float) {
        modelName = newModelName
        scoreThreshold = newThreshold
        setupObjectDetector()
    }

    private fun logTensorStructure(tflite: Interpreter) {
        val sb = StringBuilder()
        sb.append("Đã nạp $modelName | input=${inputWidth}x${inputHeight} ($inputDataType) | anchors=${anchors.size / 4} | threshold=$scoreThreshold")
        for (i in 0 until tflite.outputTensorCount) {
            val t = tflite.getOutputTensor(i)
            sb.append("\n  Output[$i]: name='${t.name()}', shape=${t.shape().contentToString()}, type=${t.dataType()}")
        }
        Log.i(TAG, sb.toString())
    }

    private fun buildEfficientDetAnchors(imgHeight: Int, imgWidth: Int): FloatArray {
        val strides = intArrayOf(8, 16, 32, 64, 128)
        val scales = floatArrayOf(1.0f, 1.2599211f, 1.5874011f)
        val aspectRatios = floatArrayOf(1.0f, 2.0f, 0.5f)
        val anchorScale = 3.0f

        var totalAnchors = 0
        for (stride in strides) {
            val gridH = ceil(imgHeight.toDouble() / stride).toInt()
            val gridW = ceil(imgWidth.toDouble() / stride).toInt()
            totalAnchors += gridH * gridW * scales.size * aspectRatios.size
        }

        val result = FloatArray(totalAnchors * 4)
        var offset = 0

        for (stride in strides) {
            val gridH = ceil(imgHeight.toDouble() / stride).toInt()
            val gridW = ceil(imgWidth.toDouble() / stride).toInt()

            // Fixed anchors in the asset cover the full grid. The last level is
            // 4 x 4 at 448 px, so its effective stride is 112, not 128.
            for (y in 0 until gridH) {
                val ay = (y + 0.5f) / gridH
                for (x in 0 until gridW) {
                    val ax = (x + 0.5f) / gridW
                    for (scale in scales) {
                        for (ar in aspectRatios) {
                            val sqrtAr = sqrt(ar)
                            val ah = anchorScale * scale / (gridH * sqrtAr)
                            val aw = anchorScale * scale * sqrtAr / gridW

                            result[offset] = ay
                            result[offset + 1] = ax
                            result[offset + 2] = ah
                            result[offset + 3] = aw
                            offset += 4
                        }
                    }
                }
            }
        }
        return result
    }

    private fun loadModelBuffer(fileName: String): ByteBuffer {
        val assetManager = context.applicationContext.assets
        return try {
            val afd = assetManager.openFd(fileName)
            FileInputStream(afd.fileDescriptor).use { inputStream ->
                inputStream.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    afd.startOffset,
                    afd.declaredLength
                )
            }
        } catch (_: Exception) {
            val bytes = assetManager.open(fileName).use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size)
                .order(ByteOrder.nativeOrder())
                .apply {
                    put(bytes)
                    rewind()
                }
        }
    }

    @Synchronized
    fun detectFromBitmap(
        bitmap: Bitmap,
        rotationDegrees: Int = 0,
        roiNormalized: RectF = RectF(0f, 0f, 1f, 1f)
    ): FrameDetectionOutput {
        val tflite = interpreter
        if (tflite == null) {
            if (!hasReportedInitError && lastInitError != null) {
                hasReportedInitError = true
                onError?.invoke(lastInitError!!)
            }
            return FrameDetectionOutput(
                detections = emptyList(),
                countedPeople = 0,
                totalDetectedPeople = 0,
                inferenceTimeMs = 0L
            )
        }

        val startTime = SystemClock.uptimeMillis()

        val inputBuffer = prepareInputBuffer(bitmap, rotationDegrees)

        val outputCount = tflite.outputTensorCount
        val outputBuffers = mutableMapOf<Int, ByteBuffer>()
        val outputMap = mutableMapOf<Int, Any>()

        for (i in 0 until outputCount) {
            val outTensor = tflite.getOutputTensor(i)
            val buffer = ByteBuffer.allocateDirect(outTensor.numBytes())
                .order(ByteOrder.nativeOrder())
            outputBuffers[i] = buffer
            outputMap[i] = buffer
        }

        tflite.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputMap)

        val detections = parseRawEfficientDetOutputs(tflite, outputBuffers, roiNormalized)
        val inferenceTimeMs = SystemClock.uptimeMillis() - startTime
        if (BuildConfig.DEBUG) {
            recordBenchmarkLatency(inferenceTimeMs)
            Log.d(TAG, "EfficientDet elapsedMs=$inferenceTimeMs results=${detections.size}")
        }

        val countedPeople = detections.count { it.isInsideRoi }

        return FrameDetectionOutput(
            detections = detections,
            countedPeople = countedPeople,
            totalDetectedPeople = detections.size,
            inferenceTimeMs = inferenceTimeMs
        )
    }

    private fun recordBenchmarkLatency(latencyMs: Long) {
        frameCounter++
        if (frameCounter > 5 && latencySamplesMs.size < 50) {
            latencySamplesMs.add(latencyMs)
            if (latencySamplesMs.size == 20) {
                val sorted = latencySamplesMs.sorted()
                val median = sorted[sorted.size / 2]
                val p95 = sorted[(sorted.size * 0.95).toInt().coerceAtMost(sorted.lastIndex)]
                Log.i(TAG, "Benchmark 20 frames (sau warmup): median=${median}ms, p95=${p95}ms")
            }
        }
    }

    private fun prepareInputBuffer(bitmap: Bitmap, rotationDegrees: Int): ByteBuffer {
        val uprightBitmap = if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }

        val resizedBitmap = if (uprightBitmap.width != inputWidth || uprightBitmap.height != inputHeight) {
            Bitmap.createScaledBitmap(uprightBitmap, inputWidth, inputHeight, true)
        } else {
            uprightBitmap
        }

        val pixelCount = inputWidth * inputHeight
        val pixels = IntArray(pixelCount)
        resizedBitmap.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)

        if (resizedBitmap !== uprightBitmap) resizedBitmap.recycle()
        if (uprightBitmap !== bitmap) uprightBitmap.recycle()

        return if (inputDataType == DataType.UINT8) {
            val buffer = ByteBuffer.allocateDirect(pixelCount * 3).order(ByteOrder.nativeOrder())
            for (pixel in pixels) {
                buffer.put(((pixel shr 16) and 0xFF).toByte())
                buffer.put(((pixel shr 8) and 0xFF).toByte())
                buffer.put((pixel and 0xFF).toByte())
            }
            buffer.rewind()
            buffer
        } else {
            val buffer = ByteBuffer.allocateDirect(pixelCount * 3 * 4).order(ByteOrder.nativeOrder())
            for (pixel in pixels) {
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                buffer.putFloat((r - 127.5f) / 127.5f)
                buffer.putFloat((g - 127.5f) / 127.5f)
                buffer.putFloat((b - 127.5f) / 127.5f)
            }
            buffer.rewind()
            buffer
        }
    }

    internal data class RawCandidate(
        val box: RectF,
        val score: Float
    )

    private fun parseRawEfficientDetOutputs(
        tflite: Interpreter,
        outputBuffers: Map<Int, ByteBuffer>,
        roiNormalized: RectF
    ): List<DetectionResult> {
        var classesTensorIdx = -1
        var boxesTensorIdx = -1
        var numAnchors = 0
        var numClasses = 90

        for (i in 0 until tflite.outputTensorCount) {
            val shape = tflite.getOutputTensor(i).shape()
            if (shape.size == 3 && shape[2] == 4) {
                boxesTensorIdx = i
                numAnchors = shape[1]
            } else if (shape.size == 3 && shape[2] > 4) {
                classesTensorIdx = i
                numClasses = shape[2]
            }
        }

        check(classesTensorIdx >= 0 && boxesTensorIdx >= 0 && numAnchors > 0)

        // Chỉ trích xuất kênh 0 ("person") từ buffer điểm số thay vì giải mã toàn bộ 3,38 triệu phần tử
        val personScores = readPersonChannelOnly(
            tflite = tflite,
            tensorIndex = classesTensorIdx,
            buffer = outputBuffers[classesTensorIdx]!!,
            numAnchors = numAnchors,
            numClasses = numClasses
        )

        // EffDet-L2-INT8 has a logistic score head (person = channel 0).
        // DETECTOR_METADATA specifies sigmoid_score=false and four unit scales.
        check(tflite.getOutputTensor(classesTensorIdx).shape()[1] == numAnchors)
        check(numClasses == 90 && anchors.size == numAnchors * 4)
        check(tflite.getOutputTensor(boxesTensorIdx).dataType() == DataType.FLOAT32)
        val boxes = outputBuffers.getValue(boxesTensorIdx).apply { rewind() }.asFloatBuffer()

        val candidates = ArrayList<RawCandidate>(32)
        var bestScoreDebug = 0f

        for (a in 0 until numAnchors) {
            val score = personScores[a]
            if (score > bestScoreDebug) bestScoreDebug = score
            if (!acceptPersonScore(score, scoreThreshold)) continue

            val i = a * 4
            val box = decodePersonBox(anchors, i, boxes.get(i), boxes.get(i + 1), boxes.get(i + 2), boxes.get(i + 3))
            if (!box.width().isFinite() || !box.height().isFinite()) continue
            val w = box.width()
            val h = box.height()
            // Loại bỏ nhiễu quá nhỏ hoặc hộp bao trùm toàn bộ khung hình (màn hình/tường)
            if (w < 0.025f || h < 0.04f) continue
            if (w > 0.92f && h > 0.92f) continue

            candidates.add(RawCandidate(box = box, score = score))
        }

        if (BuildConfig.DEBUG && frameCounter % 20 == 1) {
            Log.d(
                TAG,
                String.format(
                    Locale.US,
                    "Khung #%d | threshold=%.2f | maxPerson=%.3f | raw=%d",
                    frameCounter,
                    scoreThreshold,
                    bestScoreDebug,
                    candidates.size
                )
            )
        }

        val nmsPassed = applyNms(candidates, iouThreshold = 0.40f, limit = maxResults)

        return nmsPassed.map { item ->
            val isInsideRoi = roiNormalized.includesCenter(item.box)
            DetectionResult(
                normalizedBox = item.box,
                score = item.score,
                label = Constants.PERSON_LABEL,
                isInsideRoi = isInsideRoi
            )
        }
    }

    private fun readPersonChannelOnly(
        tflite: Interpreter,
        tensorIndex: Int,
        buffer: ByteBuffer,
        numAnchors: Int,
        numClasses: Int
    ): FloatArray {
        buffer.rewind()
        val tensor = tflite.getOutputTensor(tensorIndex)
        val params = tensor.quantizationParams()
        val scale = params.scale
        val zeroPoint = params.zeroPoint

        return when (tensor.dataType()) {
            DataType.FLOAT32 -> {
                val floatBuf = buffer.asFloatBuffer()
                FloatArray(numAnchors) { a -> floatBuf.get(a * numClasses) }
            }
            DataType.UINT8 -> {
                FloatArray(numAnchors) { a ->
                    val unsigned = buffer.get(a * numClasses).toInt() and 0xFF
                    if (scale == 0f) unsigned.toFloat() else (unsigned - zeroPoint) * scale
                }
            }
            DataType.INT8 -> {
                FloatArray(numAnchors) { a ->
                    val signed = buffer.get(a * numClasses).toInt()
                    if (scale == 0f) signed.toFloat() else (signed - zeroPoint) * scale
                }
            }
            else -> FloatArray(numAnchors)
        }
    }

    internal fun applyNms(
        candidates: List<RawCandidate>,
        iouThreshold: Float,
        limit: Int
    ): List<RawCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val sorted = candidates.sortedByDescending { it.score }
        val selected = ArrayList<RawCandidate>(min(limit, sorted.size))

        for (candidate in sorted) {
            if (selected.size >= limit) break
            var suppressed = false
            for (kept in selected) {
                if (computeIoU(candidate.box, kept.box) > iouThreshold) {
                    suppressed = true
                    break
                }
            }
            if (!suppressed) {
                selected.add(candidate)
            }
        }
        // A wide hypothesis spanning parts of two people can have low IoU with
        // either individual. Only remove it if BOTH stronger boxes survive NMS.
        val people = ArrayList<RawCandidate>(selected.size)
        for (candidate in selected) {
            if (!spansTwoPeople(candidate, people)) people.add(candidate)
        }
        return people
    }

    private fun spansTwoPeople(candidate: RawCandidate, kept: List<RawCandidate>): Boolean {
        val box = candidate.box
        if (box.width() >= box.height()) return false
        var left: RectF? = null
        var right: RectF? = null
        for (other in kept) {
            val person = other.box
            if (other.score <= candidate.score || person.width() >= box.width()) continue
            // A bridge can stop just short of either centre. Require substantial
            // horizontal support on both sides and nearly the same vertical extent.
            val width = min(box.right, person.right) - max(box.left, person.left)
            if (width < .4f * person.width()) continue
            val overlap = min(box.bottom, person.bottom) - max(box.top, person.top)
            if (overlap < .75f * max(box.height(), person.height())) continue
            if (person.centerX() < box.centerX()) {
                if (left == null || person.right < left.right) left = person
            } else {
                if (right == null || person.left > right.left) right = person
            }
        }
        // Strongly overlapping neighbours could be a genuine occluded group.
        return left != null && right != null &&
            left.right - right.left <= .2f * min(left.width(), right.width())
    }

    private fun computeIoU(a: RectF, b: RectF): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)

        val interW = max(0f, interRight - interLeft)
        val interH = max(0f, interBottom - interTop)
        val interArea = interW * interH
        if (interArea <= 0f) return 0f

        val areaA = (a.right - a.left) * (a.bottom - a.top)
        val areaB = (b.right - b.left) * (b.bottom - b.top)
        val unionArea = areaA + areaB - interArea
        return if (unionArea > 0f) interArea / unionArea else 0f
    }

    @Synchronized
    fun close() {
        interpreter?.close()
        interpreter = null
    }

    companion object {
        private const val TAG = "QueueLensML"
    }
}

internal fun acceptPersonScore(score: Float, threshold: Float) = score >= threshold && score <= 1f

// Raw offsets are Y, X, log(height), log(width). Clip only after decoding.
internal fun decodePersonBox(
    anchors: FloatArray, i: Int, dy: Float, dx: Float, dh: Float, dw: Float
): RectF {
    val ah = anchors[i + 2]
    val aw = anchors[i + 3]
    val y = anchors[i] + dy * ah
    val x = anchors[i + 1] + dx * aw
    val halfH = exp(dh) * ah / 2f
    val halfW = exp(dw) * aw / 2f
    return RectF(
        (x - halfW).coerceIn(0f, 1f), (y - halfH).coerceIn(0f, 1f),
        (x + halfW).coerceIn(0f, 1f), (y + halfH).coerceIn(0f, 1f)
    )
}
