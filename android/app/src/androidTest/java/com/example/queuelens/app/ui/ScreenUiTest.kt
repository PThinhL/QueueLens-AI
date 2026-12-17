package com.example.queuelens.app.ui

import android.content.Intent
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.queuelens.app.R
import com.example.queuelens.app.data.model.response.LatestReportDto
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.databinding.ActivityMainBinding
import com.example.queuelens.app.databinding.ItemNearbyLocationBinding
import com.example.queuelens.app.ui.auth.RECOVERY_EMAIL
import com.example.queuelens.app.ui.auth.RegisterActivity
import com.example.queuelens.app.ui.auth.ResetPasswordActivity
import com.example.queuelens.app.ui.main.configureTabInsets
import com.example.queuelens.app.ui.nearby.NearbyLocationAdapter
import com.example.queuelens.app.ui.scanner.showPhotoCounterPicker
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val fixture = NearbyLocationItem(id = 1, name = "Quầy A", activeCounters = 1, avgServiceSec = 45.0)

    private fun checkSafeTop(view: View) {
        val point = IntArray(2)
        view.getLocationInWindow(point)
        val bars = requireNotNull(ViewCompat.getRootWindowInsets(view)).getInsets(
            WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
        )
        assertTrue(view.isShown)
        assertTrue(point[1] >= bars.top + 8 * view.resources.displayMetrics.density)
        assertTrue(point[0] >= bars.left)
    }

    @Test fun tabTitlesClearCutoutAndNavigation() {
        // Inflate the actual tab layouts in a blank activity window without fetching account data.
        ActivityScenario.launch(RegisterActivity::class.java).use { scenario ->
            lateinit var ui: ActivityMainBinding
            scenario.onActivity { activity ->
                // This test host originally held a standalone form. MainActivity has no form insets.
                val host = activity.findViewById<View>(android.R.id.content)
                ViewCompat.setOnApplyWindowInsetsListener(host, null)
                host.setPadding(0, 0, 0, 0)
                activity.configureTabInsets()
                ui = ActivityMainBinding.inflate(activity.layoutInflater)
                activity.setContentView(ui.root)
            }
            for ((layout, title) in listOf(R.layout.fragment_nearby to "Hàng chờ lân cận",
                R.layout.fragment_profile to "Tài khoản cá nhân")) {
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.beginTransaction()
                        .replace(R.id.fragmentContainer, Fragment(layout)).commitNow()
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    val found = arrayListOf<View>()
                    ui.root.findViewsWithText(found, title, View.FIND_VIEWS_WITH_TEXT)
                    checkSafeTop(found.single())
                    val top = requireNotNull(ViewCompat.getRootWindowInsets(ui.root))
                        .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()).top
                    assertEquals(top, ui.fragmentContainer.getChildAt(0).paddingTop)
                    assertEquals(0, ui.fragmentContainer.top)
                    assertTrue(ui.fragmentContainer.bottom <= ui.bottomNavigation.top)
                    assertEquals(0, ui.fragmentContainer.paddingTop)
                }
            }
        }
    }

    @Test fun recoveryScreenUsesSafeContentWithoutRequestingCode() {
        val intent = Intent(instrumentation.targetContext, ResetPasswordActivity::class.java)
            .putExtra(RECOVERY_EMAIL, "ui@example.invalid")
        ActivityScenario.launch<ResetPasswordActivity>(intent).use { scenario ->
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity -> checkSafeTop(activity.findViewById(R.id.tvInstructions)) }
        }
    }

    @Test fun staleAndMissingReportsClearRecycledBadges() {
        ActivityScenario.launch(RegisterActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val adapter = NearbyLocationAdapter {}
                val holder = adapter.onCreateViewHolder(activity.findViewById(android.R.id.content), 0)
                val row = ItemNearbyLocationBinding.bind(holder.itemView)
                val latest = LatestReportDto(minutesAgo = 1, isStale = false, crowdLevel = "LOW")
                holder.bind(fixture.copy(latestReport = latest, sampleCount = 1))
                assertTrue(row.tvServiceSpeed.isVisible)
                assertTrue(row.layoutLatestReport.isVisible && row.tvCrowdBadge.isVisible)
                holder.bind(fixture.copy(latestReport = latest.copy(minutesAgo = 141, isStale = true)))
                assertFalse(row.tvServiceSpeed.isVisible)
                assertFalse(row.layoutLatestReport.isVisible || row.tvCrowdBadge.isVisible)
                assertTrue(row.tvNoReportHint.text.contains("141 phút"))
                holder.bind(fixture)
                assertFalse(row.layoutLatestReport.isVisible || row.tvCrowdBadge.isVisible)
                assertFalse(row.tvNoReportHint.text.contains("141"))
            }
        }
    }

    @Test fun selectionAloneDoesNotConfirmAPhotoCounter() {
        ActivityScenario.launch(RegisterActivity::class.java).use { scenario ->
            var confirmed: NearbyLocationItem? = null
            lateinit var dialog: AlertDialog
            scenario.onActivity {
                dialog = showPhotoCounterPicker(it, listOf(fixture)) { counter -> confirmed = counter }
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                val confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                assertFalse(confirm.isEnabled)
                val list = dialog.listView
                list.performItemClick(list.getChildAt(0), 0, list.getItemIdAtPosition(0))
                assertTrue(confirm.isEnabled)
                assertNull(confirmed)
                confirm.performClick()
            }
            instrumentation.waitForIdleSync()
            assertEquals(fixture, confirmed)
        }
    }
}
