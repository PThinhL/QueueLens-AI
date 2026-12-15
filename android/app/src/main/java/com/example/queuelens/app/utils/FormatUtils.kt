package com.example.queuelens.app.utils

import android.graphics.Color
import java.util.Locale
import kotlin.math.roundToInt

object FormatUtils {

    //Chuyển đổi số giây dự kiến sang chuỗi tiếng Việt dễ đọc (VD: "Dưới 1 phút", "12 phút", "1 giờ 15 phút")
    fun formatWaitDuration(totalSeconds: Int): String {
        if (totalSeconds <= 0) return "Không cần chờ"
        if (totalSeconds < 60) return "Dưới 1 phút"

        val totalMinutes = (totalSeconds / 60.0).roundToInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60

        return when {
            hours == 0 -> "$totalMinutes phút"
            minutes == 0 -> "$hours giờ"
            else -> "$hours giờ $minutes phút"
        }
    }

    //Định dạng đồng hồ bấm giờ MM:SS (hoặc HH:MM:SS) cho hộp thoại theo dõi lượt chờ thực tế
    fun formatStopwatch(elapsedSeconds: Int): String {
        val safeSec = elapsedSeconds.coerceAtLeast(0)
        val hours = safeSec / 3600
        val minutes = (safeSec % 3600) / 60
        val seconds = safeSec % 60

        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    //Nhãn tiếng Việt tương ứng với mức độ đông đúc từ Backend (LOW / MEDIUM / HIGH)
    fun getCrowdLevelLabel(crowdLevel: String?): String {
        return when (crowdLevel?.uppercase(Locale.US)) {
            "LOW" -> "Thưa"
            "MEDIUM" -> "Vừa phải"
            "HIGH" -> "Đông đúc"
            else -> "Chưa rõ"
        }
    }

    //Mã màu trạng thái tương ứng với mức độ đông đúc
    fun getCrowdLevelColor(crowdLevel: String?): Int {
        return when (crowdLevel?.uppercase(Locale.US)) {
            "LOW" -> Color.parseColor("#16A34A")    // Xanh lá
            "MEDIUM" -> Color.parseColor("#D97706") // Cam hổ phách
            "HIGH" -> Color.parseColor("#DC2626")   // Đỏ
            else -> Color.parseColor("#64748B")     // Xám
        }
    }

    fun formatDistanceKm(distanceKm: Double): String {
        return if (distanceKm < 1.0) {
            "${(distanceKm * 1000).roundToInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", distanceKm)
        }
    }

    fun formatDistanceMeters(distanceMeters: Double): String {
        return "${distanceMeters.roundToInt()} m"
    }
}