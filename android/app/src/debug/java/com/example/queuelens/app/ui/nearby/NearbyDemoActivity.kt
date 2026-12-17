package com.example.queuelens.app.ui.nearby

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.example.queuelens.app.databinding.ActivityNearbyDemoBinding
import com.example.queuelens.app.databinding.ItemDemoCounterBinding
import com.example.queuelens.app.ui.insights.QueueTwin
import com.example.queuelens.app.ui.insights.duration
import com.example.queuelens.app.ui.setFormContent

/** A single shared service interval for all queues in this scenario. */
internal class DemoComparison(peopleAhead: List<Int>, seconds: Int) {
    val waits = peopleAhead.map { it * seconds }
    val minimum = waits.min()
    val shortestIndices = waits.indices.filter { waits[it] == minimum }
}

/** Debug-only teaching examples. No location IDs, report models, or network dependencies. */
class NearbyDemoActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = ActivityNearbyDemoBinding.inflate(layoutInflater)
        setFormContent(ui.root)
        ui.back.setOnClickListener { finish() }
        ui.showComparison.setOnCheckedChangeListener { _, checked ->
            ui.comparison.isVisible = checked
        }

        val queues = listOf(2, 5, 9, 14)
        val rows = queues.mapIndexed { index, people ->
            ItemDemoCounterBinding.inflate(layoutInflater, ui.examples, true).apply {
                counterName.text = "Quầy ${'A' + index}"
                simulation.text = "Mô phỏng"
                ahead.text = "$people người phía trước"
                // Fixed scale so increasing service time visibly lengthens every bar.
                waitBar.max = queues.max() * ui.service.valueTo.toInt()
            }
        }
        fun render(seconds: Int) {
            ui.serviceLabel.text = "$seconds giây"
            val scenario = DemoComparison(queues, seconds)
            val names = scenario.shortestIndices.joinToString(", ") { rows[it].counterName.text }
            val label = if (scenario.shortestIndices.size > 1) "Đồng hạng · $names" else names
            ui.shortest.text = "$label · ${duration(scenario.minimum)}"
            rows.forEachIndexed { index, row ->
                val wait = scenario.waits[index]
                row.waitTime.text = duration(wait)
                row.waitBar.progress = wait
            }
        }
        ui.service.setLabelFormatter { "${it.toInt()} giây" }
        ui.service.value = QueueTwin.baseline.seconds.toFloat()
        ui.service.addOnChangeListener { _, value, _ -> render(value.toInt()) }
        render(ui.service.value.toInt())
    }
}
