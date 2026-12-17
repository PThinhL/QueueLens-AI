package com.example.queuelens.app.ui.scanner

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.core.view.isVisible
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.databinding.WaitExplanationBinding
import com.example.queuelens.app.ui.insights.duration
import java.math.BigDecimal

internal fun serviceLabel(seconds: Double): String =
    BigDecimal.valueOf(seconds.coerceAtLeast(1.0)).stripTrailingZeros().toPlainString().replace('.', ',')

internal fun ResolveEstimateData.explanation(): String {
    val origin = location.inheritanceSource
    val source = when (origin?.type) {
        "NEARBY_CATEGORY_PEER" -> "Quầy cùng loại gần đây" + (origin.peer?.let { " · $it" } ?: "")
        "CATEGORY_DEFAULT" -> "Mức mặc định của loại quầy"
        else -> null
    }
    val counter = NearbyLocationItem(
        id = location.id, name = location.name, avgServiceSec = location.avgServiceSec,
        activeCounters = location.activeCounters ?: 0, sampleCount = location.sampleCount
    )
    return waitExplanation(counter, estimation.aiCount, estimation.confirmedCount,
        estimation.predictedWaitSec, source)
}

// The result belongs to this scan. Never substitute a newer Nearby report or a moving camera count.
internal fun waitExplanation(
    counter: NearbyLocationItem,
    ai: Int?,
    confirmed: Int,
    liveSeconds: Int? = null,
    origin: String? = null
): String = buildString {
    val calculated = referenceWaitSeconds(confirmed, counter)
    val result = liveSeconds ?: calculated
    appendLine(if (liveSeconds == null) "Ảnh · Ước tính tham khảo" else "Lượt quét trực tiếp · Ước tính từ máy chủ")
    appendLine(counter.name.ifBlank { "Chưa xác định quầy" })
    appendLine()
    appendLine("AI phát hiện · ${ai?.takeIf { it >= 0 }?.let { "$it người" } ?: "Chưa rõ"}")
    appendLine("Bạn xác nhận · $confirmed người")
    appendLine()
    appendLine("Thời gian chờ trước khi bạn được phục vụ")
    appendLine("Số người đã xác nhận × thời gian phục vụ mỗi người ÷ số quầy hoạt động. Làm tròn đến giây.")
    val service = counter.avgServiceSec.takeIf { it.isFinite() && it > 0 }?.let(::serviceLabel)
    if (service != null) {
        appendLine()
        appendLine("$service giây/người · " + if (counter.activeCounters > 0)
            "${counter.activeCounters} quầy" else "Chưa rõ số quầy")
        val source = origin ?: if (counter.sampleCount > 0)
            "Trung bình tại quầy (${counter.sampleCount} mẫu)" else "Thông số quầy từ máy chủ, chưa có mẫu tại quầy"
        appendLine("Nguồn · $source")
    }
    if (calculated != null) {
        if (calculated == result) {
            appendLine()
            appendLine("$confirmed × $service ÷ ${counter.activeCounters} ≈ ${duration(calculated)}")
        } else appendLine("Thông số trả về chưa khớp với kết quả máy chủ.")
    } else appendLine("Chưa đủ dữ liệu để kiểm tra phép tính tại quầy.")
    appendLine()
    append("Giả định các quầy chia đều công việc và giữ cùng tốc độ. Thời gian chờ không bao gồm thời gian phục vụ bạn. Queue Twin tính đến khi cả nhóm được phục vụ xong nên làm tròn lên theo lượt.")
    if (calculated == null || calculated != result) {
        append("\nChờ dự kiến · ${result?.takeIf { it >= 0 }?.let(::duration) ?: "Chưa đủ dữ liệu"}")
    }
}

internal fun WaitExplanationBinding.bindDetails(description: String) {
    details.text = SpannableString(description).apply {
        // Emphasize the result type and the substituted equation.
        setSpan(StyleSpan(Typeface.BOLD), 0, description.substringBefore('\n').length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val equation = description.indexOf('≈')
        if (equation >= 0) {
            val start = description.lastIndexOf('\n', equation) + 1
            val end = description.indexOf('\n', equation).takeIf { it >= 0 } ?: length
            setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    toggle.setOnClickListener {
        details.isVisible = !details.isVisible
        toggle.text = if (details.isVisible) "Thu gọn giải thích" else "Vì sao dự đoán như vậy?"
    }
}
