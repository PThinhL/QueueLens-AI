package com.example.queuelens.app.ml

import android.graphics.RectF

/**
 * Đại diện cho một đối tượng người được phát hiện trên khung hình.
 * Tọa độ [normalizedBox] được chuẩn hóa về khoảng [0f..1f] theo kích thước ảnh đầu vào
 * đã xoay đúng chiều hiển thị, giúp OverlayView vẽ khớp trên mọi tỷ lệ màn hình.
 */
data class DetectionResult(
    val normalizedBox: RectF,
    val score: Float,
    val label: String,
    val isInsideRoi: Boolean
)

//Kết quả tổng hợp của 1 khung hình sau khi chạy model TFLite và lọc qua vùng quét (ROI).
data class FrameDetectionOutput(
    val detections: List<DetectionResult>,
    val countedPeople: Int,
    val totalDetectedPeople: Int,
    val inferenceTimeMs: Long
) {
    fun inRegion(roi: RectF): FrameDetectionOutput {
        val updated = detections.map { it.copy(isInsideRoi = roi.includesCenter(it.normalizedBox)) }
        return copy(detections = updated, countedPeople = updated.count { it.isInsideRoi })
    }
}

internal fun RectF.includesCenter(box: RectF) = contains(box.centerX(), box.centerY())
