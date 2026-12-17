package com.example.queuelens.app.ui.insights

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.example.queuelens.app.R
import com.example.queuelens.app.databinding.ActivityInsightsBinding
import com.example.queuelens.app.databinding.ItemRoadmapBinding
import com.example.queuelens.app.ui.setFormContent
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

class InsightsActivity : AppCompatActivity() {
    private lateinit var ui: ActivityInsightsBinding
    private val baseline = QueueTwin.baseline
    private val percent = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
        maximumFractionDigits = 1
        roundingMode = java.math.RoundingMode.HALF_UP
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityInsightsBinding.inflate(layoutInflater)
        setFormContent(ui.root)
        ui.back.setOnClickListener { finish() }
        ui.reset.setOnClickListener { reset() }
        ui.people.setLabelFormatter { "${it.toInt()} người" }
        ui.service.setLabelFormatter { "${it.toInt()} giây" }
        ui.counters.setLabelFormatter { "${it.toInt()} quầy" }
        bindRoadmap()
        reset()
        // Material restores each slider by view ID, including after process recreation.
        listOf(ui.people, ui.service, ui.counters).forEach { slider ->
            slider.addOnChangeListener { _, _, _ -> render() }
        }
        render()
    }

    private fun bindRoadmap() {
        fun concept(iconId: Int, name: String, summary: String) {
            val item = ItemRoadmapBinding.inflate(layoutInflater, ui.roadmap, true)
            item.icon.setImageResource(iconId)
            item.title.text = name
            item.description.text = summary
        }
        concept(R.drawable.ic_route, "Smart Queue Choice",
            "So sánh các quầy gần bạn theo thời gian đi, thời gian chờ và độ mới của báo cáo.")
        concept(R.drawable.ic_clock, "Best Time to Go", "Tìm giờ ít đông từ lịch sử hàng chờ.")
        concept(R.drawable.ic_arrival, "Smart Arrival", "Ước tính hàng chờ lúc bạn đến.")
        concept(R.drawable.ic_shield, "Privacy Lens", "Làm mờ khuôn mặt ngay trên thiết bị.")
        concept(R.drawable.ic_nav_scanner, "Advanced Smart Counter Recognition",
            "Phân biệt các quầy có hình ảnh tương tự.")
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        render()
    }

    private fun reset() = with(ui) {
        people.value = baseline.people.toFloat()
        service.value = baseline.seconds.toFloat()
        counters.value = baseline.counters.toFloat()
    }

    private fun render() = with(ui) {
        val scenario = QueueTwin(people.value.toInt(), service.value.toInt(), counters.value.toInt())
        peopleLabel.text = "${scenario.people} người"
        serviceLabel.text = "${scenario.seconds} giây"
        countersLabel.text = "${scenario.counters} quầy"
        val time = scenario.completionSeconds
        val original = baseline.completionSeconds
        val delta = time - original
        result.text = duration(time)
        difference.text = when {
            delta == 0 -> "So với ban đầu"
            delta < 0 -> "Nhanh hơn ${duration(abs(delta))}"
            else -> "Lâu hơn ${duration(delta)}"
        }
        val change = scenario.percentageChangeFrom(baseline)
        percentage.text = when {
            delta == 0 -> "Không thay đổi"
            change == null -> null // From zero, only the absolute difference is defined.
            delta < 0 -> "Giảm ${percent.format(abs(change))}%"
            else -> "Tăng ${percent.format(change)}%"
        }
        percentage.isVisible = percentage.text.isNotEmpty()
        initialLabel.text = duration(original)
        simulatedLabel.text = duration(time)
        val scale = maxOf(1, original, time)
        initialBar.max = scale
        simulatedBar.max = scale
        initialBar.progress = original
        simulatedBar.progress = time
        equation.text = "${scenario.waves} lượt × ${scenario.seconds} giây = ${duration(time)}"
        baselineInfo.text = "Ban đầu · ${baseline.people} người, ${baseline.seconds} giây/người, ${baseline.counters} quầy"
    }
}
