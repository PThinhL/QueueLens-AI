package com.example.queuelens.app.ui

import android.graphics.Bitmap
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.queuelens.app.data.model.response.EstimationDto
import com.example.queuelens.app.data.model.response.LocationSummaryDto
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.databinding.ActivityInsightsBinding
import com.example.queuelens.app.databinding.ActivityNearbyDemoBinding
import com.example.queuelens.app.databinding.ItemDemoCounterBinding
import com.example.queuelens.app.ui.nearby.NearbyDemoActivity
import com.example.queuelens.app.databinding.BottomSheetConfirmLocationBinding
import com.example.queuelens.app.ui.insights.InsightsActivity
import com.example.queuelens.app.ui.scanner.ConfirmLocationBottomSheet
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InsightsUiTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun capture(name: String) {
        runner.waitForIdleSync()
        val prefix = InstrumentationRegistry.getArguments().getString("insightsCapture") ?: return
        Thread.sleep(750)
        val dir = File(runner.targetContext.getExternalFilesDir(null), "insights").apply { mkdirs() }
        val bitmap = requireNotNull(runner.uiAutomation.takeScreenshot())
        File(dir, "$prefix-$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    private fun InsightsActivity.binding() =
        ActivityInsightsBinding.bind(findViewById(com.example.queuelens.app.R.id.insightsScroll))

    @Test fun rapidChangesRecreationAndReset() {
        ActivityScenario.launch(InsightsActivity::class.java).use { scenario ->
            capture("unchanged")
            scenario.onActivity {
                with(it.binding()) {
                    assertEquals("Không thay đổi", percentage.text.toString())
                    people.value = 12f
                    assertEquals("Tăng 50%", percentage.text.toString())
                }
            }
            capture("increase")
            scenario.onActivity { activity ->
                with(activity.binding()) {
                    assertEquals("12 phút", result.text.toString())
                    service.value = 180f
                    for (n in 0..30) people.value = n.toFloat()
                    assertEquals("90 phút", result.text.toString())
                    people.value = 0f
                    assertEquals("0 giây", result.text.toString())
                    assertEquals("Giảm 100%", percentage.text.toString())
                    assertEquals(0, simulatedBar.progress)
                    people.value = 11f
                    counters.value = 2f
                    service.value = 45f
                }
            }
            scenario.recreate()
            capture("twin")
            scenario.onActivity { activity ->
                with(activity.binding()) {
                    assertEquals("4 phút 30 giây", result.text.toString())
                    assertEquals("Nhanh hơn 3 phút 30 giây", difference.text.toString())
                    assertEquals("Giảm 43,8%", percentage.text.toString())
                    assertEquals(5, roadmap.childCount)
                    for (i in 0 until roadmap.childCount) assertFalse(roadmap.getChildAt(i).isClickable)
                    listOf(people, service, counters).forEach {
                        assertTrue(it.height >= 48 * it.resources.displayMetrics.density)
                    }
                    assertEquals(270, simulatedBar.progress)
                    assertEquals(480, initialBar.progress)
                    reset.performClick()
                    assertEquals("Không thay đổi", percentage.text.toString())
                    assertEquals("8 phút", result.text.toString())
                    root.fullScroll(View.FOCUS_DOWN)
                }
            }
            capture("roadmap")
        }
    }

    @Test fun demoUsesOnlyTheSelectedAssumption() {
        ActivityScenario.launch(NearbyDemoActivity::class.java).use { scenario ->
            scenario.onActivity {
                val ui = ActivityNearbyDemoBinding.bind(it.findViewById(com.example.queuelens.app.R.id.demoScroll))
                assertEquals(4, ui.examples.childCount)
                assertEquals(View.GONE, ui.comparison.visibility)
                ui.showComparison.performClick()
                assertEquals("Quầy A · 2 phút", ui.shortest.text.toString())
                ui.service.value = 45f
            }
            scenario.recreate()
            capture("demo")
            scenario.onActivity {
                val ui = ActivityNearbyDemoBinding.bind(it.findViewById(com.example.queuelens.app.R.id.demoScroll))
                assertEquals(45f, ui.service.value, 0f)
                assertEquals(View.VISIBLE, ui.comparison.visibility)
                assertEquals("Quầy A · 1 phút 30 giây", ui.shortest.text.toString())
                ui.showComparison.performClick()
                assertEquals(View.GONE, ui.comparison.visibility)
                listOf(90, 225, 405, 630).forEachIndexed { index, time ->
                    val row = ItemDemoCounterBinding.bind(ui.examples.getChildAt(index))
                    assertEquals("Mô phỏng", row.simulation.text.toString())
                    assertEquals(time, row.waitBar.progress)
                    assertEquals(com.example.queuelens.app.ui.insights.duration(time), row.waitTime.text.toString())
                    assertFalse(row.root.isClickable)
                }
            }
        }
    }

    // Local view fixture only. No scanner, repository, network or feedback submission.
    @Test fun expandLiveDetails() {
        ActivityScenario.launch(InsightsActivity::class.java).use { scenario ->
            val sheet = ConfirmLocationBottomSheet.newInstance(ResolveEstimateData(
                -1, LocationSummaryDto(1, "Quầy kiểm thử", "TEST", avgServiceSec = 45.0,
                    sampleCount = 4, activeCounters = 2),
                EstimationDto(8, 7, 158, "MEDIUM")
            ))
            scenario.onActivity { sheet.showNow(it.supportFragmentManager, "fixture") }
            runner.waitForIdleSync()
            scenario.onActivity {
                val panel = BottomSheetConfirmLocationBinding.bind(sheet.requireView()).explanation
                assertEquals(View.GONE, panel.details.visibility)
                panel.toggle.performClick()
                assertEquals(View.VISIBLE, panel.details.visibility)
                assertTrue(panel.details.text.contains("7 × 45 ÷ 2"))
                assertTrue(panel.details.text.contains("trước khi bạn được phục vụ"))
                assertTrue(panel.details.text.contains("cả nhóm được phục vụ xong"))
            }
            capture("explanation")
            scenario.onActivity { sheet.dismissNow() }
        }
    }
}
