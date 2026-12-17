package com.example.queuelens.app.ui.scanner

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import com.example.queuelens.app.R
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.example.queuelens.app.ml.DetectionResult
import com.example.queuelens.app.utils.Constants
import kotlin.math.roundToInt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class OverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private enum class TouchMode {
        NONE,
        DRAG_MOVE,
        RESIZE_TL,
        RESIZE_TR,
        RESIZE_BL,
        RESIZE_BR,
        DRAW_NEW
    }

    private val density = resources.displayMetrics.density
    private val cornerHitRadiusPx = 28f * density
    private val cornerBracketLenPx = 22f * density
    private val minRoiSizePx = 72f * density

    // Tọa độ vùng quét chuẩn hóa [0f..1f] dùng chung an toàn giữa luồng UI và luồng CameraX
    private val defaultRegion = RectF(
        Constants.DEFAULT_ROI_LEFT,
        Constants.DEFAULT_ROI_TOP,
        Constants.DEFAULT_ROI_RIGHT,
        Constants.DEFAULT_ROI_BOTTOM
    )

    private val roiNormalized = RectF(defaultRegion)
    private var isFullScreenMode = false
    private var detections: List<DetectionResult> = emptyList()

    private var touchMode = TouchMode.NONE
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var drawAnchorX = 0f
    private var drawAnchorY = 0f
    private val backupRoi = RectF()

    var onRoiChanged: ((RectF) -> Unit)? = null

    // Lớp phủ tối nhẹ bên ngoài khung ROI để làm nổi bật vùng đếm
    private val scrimPaint = Paint().apply {
        color = context.getColor(R.color.scan_scrim)
        style = Paint.Style.FILL
    }

    // Viền khung ROI chính
    private val roiBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.cream)
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
        strokeWidth = 2f * density
    }

    // 4 góc kéo thả của khung ROI
    private val roiCornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.cream)
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.SQUARE
    }

    // Khung bao người ĐỨNG TRONG vùng quét (được tính vào số đếm)
    private val insideBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.mint)
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val darkEdge = Paint(insideBoxPaint).apply {
        color = context.getColor(R.color.roast)
        strokeWidth = 4f * density
    }
    private val regionEdge = Paint(darkEdge).apply { pathEffect = roiBorderPaint.pathEffect }

    private val insideBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.roast)
        style = Paint.Style.FILL
    }

    // Khung bao người ĐỨNG NGOÀI vùng quét (bị loại khỏi hàng chờ)
    private val outsideBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.scan_dim)
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        pathEffect = DashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
    }

    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.mint)
        textSize = 12f * density
        isFakeBoldText = true
    }

    private val roiHintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.cream)
        textSize = 12f * density
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 1f, Color.BLACK)
    }

    @Synchronized
    fun getNormalizedRoi(): RectF {
        return if (isFullScreenMode) {
            RectF(0f, 0f, 1f, 1f)
        } else {
            RectF(roiNormalized)
        }
    }

    @Synchronized
    fun restoreRegion(region: RectF) {
        roiNormalized.set(region)
        setFullScreenMode(false)
    }

    @Synchronized
    fun setFullScreenMode(fullScreen: Boolean) {
        isFullScreenMode = fullScreen
        notifyRoiUpdated()
        invalidate()
    }

    // Keep camera coordinates relative to the entire preview, including behind the controls.
    @Synchronized
    fun fitDefaultRegion(width: Int, height: Int, left: Int, top: Int, right: Int, bottom: Int) {
        if (width == 0 || height == 0 || right <= left || bottom <= top) return
        val w = right - left
        val h = bottom - top
        val usingDefault = roiNormalized == defaultRegion
        defaultRegion.set(
            (left + w * Constants.DEFAULT_ROI_LEFT) / width,
            (top + min(36f * density, h * .18f)) / height,
            (left + w * Constants.DEFAULT_ROI_RIGHT) / width,
            (bottom - min(24f * density, h * .12f)) / height
        )
        if (usingDefault) roiNormalized.set(defaultRegion)
        invalidate()
    }

    @Synchronized
    fun resetToDefaultRoi() {
        isFullScreenMode = false
        roiNormalized.set(defaultRegion)
        notifyRoiUpdated()
        invalidate()
    }

    fun updateDetections(newDetections: List<DetectionResult>) {
        detections = newDetections
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val viewW = width.toFloat()
        val viewH = height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        // 1. Vẽ vùng quét (ROI) nếu không ở chế độ đếm toàn khung hình
        if (!isFullScreenMode) {
            val roiPx = synchronized(this) {
                RectF(
                    roiNormalized.left * viewW,
                    roiNormalized.top * viewH,
                    roiNormalized.right * viewW,
                    roiNormalized.bottom * viewH
                )
            }

            // Làm tối 4 phần xung quanh khung ROI
            canvas.drawRect(0f, 0f, viewW, roiPx.top, scrimPaint)
            canvas.drawRect(0f, roiPx.bottom, viewW, viewH, scrimPaint)
            canvas.drawRect(0f, roiPx.top, roiPx.left, roiPx.bottom, scrimPaint)
            canvas.drawRect(roiPx.right, roiPx.top, viewW, roiPx.bottom, scrimPaint)

            // Vẽ viền khung & 4 góc cầm kéo
            canvas.drawRect(roiPx, regionEdge)
            canvas.drawRect(roiPx, roiBorderPaint)
            drawCornerBrackets(canvas, roiPx)

            // Vẽ dòng hướng dẫn nhỏ phía trên khung ROI
            val hintY = (roiPx.top - 8f * density).coerceAtLeast(18f * density)
            if (detections.isEmpty()) {
                canvas.drawText("Kéo góc để chỉnh vùng", roiPx.left, hintY, roiHintTextPaint)
            }
        }

        // Draw boxes before badges so later strokes never cover a confidence digit.
        for (item in detections) {
            val boxPx = RectF(
                item.normalizedBox.left * viewW,
                item.normalizedBox.top * viewH,
                item.normalizedBox.right * viewW,
                item.normalizedBox.bottom * viewH
            )

            val boxPaint = if (item.isInsideRoi) insideBoxPaint else outsideBoxPaint
            if (item.isInsideRoi) canvas.drawRect(boxPx, darkEdge)
            canvas.drawRect(boxPx, boxPaint)
        }
        val occupied = mutableListOf<RectF>()
        val badgeHeight = 20f * density
        for (item in detections) {
            if (!item.isInsideRoi) continue
            val box = item.normalizedBox
            val text = "Người ${(item.score * 100).roundToInt()}%"
            val badgeWidth = labelTextPaint.measureText(text) + 10f * density
            if (badgeWidth > viewW || badgeHeight > viewH) continue
            val x = (box.left * viewW).coerceIn(0f, viewW - badgeWidth)
            val top = box.top * viewH
            val bottom = box.bottom * viewH
            for (y in floatArrayOf(top - badgeHeight, top, bottom - badgeHeight, bottom)) {
                val badge = RectF(x, y, x + badgeWidth, y + badgeHeight)
                if (y < 0 || badge.bottom > viewH || occupied.any { RectF.intersects(it, badge) }) continue
                occupied.add(badge)
                canvas.drawRoundRect(badge, 4f * density, 4f * density, insideBadgeBgPaint)
                canvas.drawText(text, x + 5f * density, badge.bottom - 5.5f * density, labelTextPaint)
                break
            }
        }
    }

    private fun drawCornerBrackets(canvas: Canvas, r: RectF) {
        val len = min(cornerBracketLenPx, min(r.width() / 3f, r.height() / 3f))

        // Góc trên-trái
        canvas.drawLine(r.left, r.top, r.left + len, r.top, roiCornerPaint)
        canvas.drawLine(r.left, r.top, r.left, r.top + len, roiCornerPaint)

        // Góc trên-phải
        canvas.drawLine(r.right - len, r.top, r.right, r.top, roiCornerPaint)
        canvas.drawLine(r.right, r.top, r.right, r.top + len, roiCornerPaint)

        // Góc dưới-trái
        canvas.drawLine(r.left, r.bottom - len, r.left, r.bottom, roiCornerPaint)
        canvas.drawLine(r.left, r.bottom, r.left + len, r.bottom, roiCornerPaint)

        // Góc dưới-phải
        canvas.drawLine(r.right - len, r.bottom, r.right, r.bottom, roiCornerPaint)
        canvas.drawLine(r.right, r.bottom - len, r.right, r.bottom, roiCornerPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isFullScreenMode || width <= 0 || height <= 0) return false

        val viewW = width.toFloat()
        val viewH = height.toFloat()
        val x = event.x.coerceIn(0f, viewW)
        val y = event.y.coerceIn(0f, viewH)
        // A fitted panorama can be smaller than the usual minimum touch size.
        val minimum = min(minRoiSizePx, min(viewW, viewH) / 3f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                synchronized(this) {
                    backupRoi.set(roiNormalized)
                    val roiPx = RectF(
                        roiNormalized.left * viewW,
                        roiNormalized.top * viewH,
                        roiNormalized.right * viewW,
                        roiNormalized.bottom * viewH
                    )

                    touchMode = detectTouchMode(x, y, roiPx)
                    lastTouchX = x
                    lastTouchY = y

                    if (touchMode == TouchMode.DRAW_NEW) {
                        drawAnchorX = x
                        drawAnchorY = y
                    }
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                synchronized(this) {
                    val roiPx = RectF(
                        roiNormalized.left * viewW,
                        roiNormalized.top * viewH,
                        roiNormalized.right * viewW,
                        roiNormalized.bottom * viewH
                    )

                    when (touchMode) {
                        TouchMode.DRAG_MOVE -> {
                            val dx = x - lastTouchX
                            val dy = y - lastTouchY
                            val boxW = roiPx.width()
                            val boxH = roiPx.height()

                            val newLeft = (roiPx.left + dx).coerceIn(0f, viewW - boxW)
                            val newTop = (roiPx.top + dy).coerceIn(0f, viewH - boxH)
                            roiPx.set(newLeft, newTop, newLeft + boxW, newTop + boxH)
                        }

                        TouchMode.RESIZE_TL -> {
                            roiPx.left = x.coerceIn(0f, max(0f, roiPx.right - minimum))
                            roiPx.top = y.coerceIn(0f, max(0f, roiPx.bottom - minimum))
                        }

                        TouchMode.RESIZE_TR -> {
                            roiPx.right = x.coerceIn(min(viewW, roiPx.left + minimum), viewW)
                            roiPx.top = y.coerceIn(0f, max(0f, roiPx.bottom - minimum))
                        }

                        TouchMode.RESIZE_BL -> {
                            roiPx.left = x.coerceIn(0f, max(0f, roiPx.right - minimum))
                            roiPx.bottom = y.coerceIn(min(viewH, roiPx.top + minimum), viewH)
                        }

                        TouchMode.RESIZE_BR -> {
                            roiPx.right = x.coerceIn(min(viewW, roiPx.left + minimum), viewW)
                            roiPx.bottom = y.coerceIn(min(viewH, roiPx.top + minimum), viewH)
                        }

                        TouchMode.DRAW_NEW -> {
                            roiPx.set(
                                min(drawAnchorX, x),
                                min(drawAnchorY, y),
                                max(drawAnchorX, x),
                                max(drawAnchorY, y)
                            )
                        }

                        TouchMode.NONE -> Unit
                    }

                    roiNormalized.set(
                        (roiPx.left / viewW).coerceIn(0f, 1f),
                        (roiPx.top / viewH).coerceIn(0f, 1f),
                        (roiPx.right / viewW).coerceIn(0f, 1f),
                        (roiPx.bottom / viewH).coerceIn(0f, 1f)
                    )
                    lastTouchX = x
                    lastTouchY = y
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                synchronized(this) {
                    val currentW = roiNormalized.width() * viewW
                    val currentH = roiNormalized.height() * viewH

                    // Nếu người dùng chỉ chạm nhầm ngoài vùng mà không kéo đủ kích thước tối thiểu, khôi phục khung cũ
                    if (touchMode == TouchMode.DRAW_NEW && (currentW < minimum || currentH < minimum)) {
                        roiNormalized.set(backupRoi)
                    }
                    touchMode = TouchMode.NONE
                    notifyRoiUpdated()
                }
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun detectTouchMode(x: Float, y: Float, roi: RectF): TouchMode {
        return when {
            hypot(x - roi.left, y - roi.top) <= cornerHitRadiusPx -> TouchMode.RESIZE_TL
            hypot(x - roi.right, y - roi.top) <= cornerHitRadiusPx -> TouchMode.RESIZE_TR
            hypot(x - roi.left, y - roi.bottom) <= cornerHitRadiusPx -> TouchMode.RESIZE_BL
            hypot(x - roi.right, y - roi.bottom) <= cornerHitRadiusPx -> TouchMode.RESIZE_BR
            roi.contains(x, y) -> TouchMode.DRAG_MOVE
            else -> TouchMode.DRAW_NEW
        }
    }

    private fun notifyRoiUpdated() {
        onRoiChanged?.invoke(getNormalizedRoi())
    }
}
