package com.example.queuelens.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.queuelens.app.R
import com.example.queuelens.app.data.model.response.*
import com.example.queuelens.app.databinding.*
import com.example.queuelens.app.ui.auth.*
import com.example.queuelens.app.ui.main.configureTabInsets
import com.example.queuelens.app.ui.nearby.NearbyLocationAdapter
import com.example.queuelens.app.ui.scanner.ActiveWaitDialog
import com.example.queuelens.app.ui.scanner.ConfirmLocationBottomSheet
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Real windows with local data. No sign-out, provider requests, location writes or timer submission. */
@RunWith(AndroidJUnit4::class)
class DesignReviewTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun capture(name: String) {
        runner.waitForIdleSync()
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        Thread.sleep(850)
        val dir = File(runner.targetContext.getExternalFilesDir(null), "review").apply { mkdirs() }
        val screenshot = requireNotNull(runner.uiAutomation.takeScreenshot())
        File(dir, "$name.png").outputStream().use {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        screenshot.recycle()
    }

    @Test fun formsAndReadOnlyResults() {
        ActivityScenario.launch(ForgotPasswordActivity::class.java).use { capture("forgot") }
        val reset = Intent(runner.targetContext, ResetPasswordActivity::class.java)
            .putExtra(RECOVERY_EMAIL, "review@example.invalid")
        ActivityScenario.launch<ResetPasswordActivity>(reset).use { capture("otp") }
        ActivityScenario.launch(RegisterActivity::class.java).use { scenario ->
            capture("register")
            // A signed-in LoginActivity redirects. Use its real binding without disturbing the session.
            lateinit var main: ActivityMainBinding
            scenario.onActivity { it.setFormContent(ActivityLoginBinding.inflate(it.layoutInflater).root) }
            capture("login")
            scenario.onActivity {
                val host = it.findViewById<View>(android.R.id.content)
                ViewCompat.setOnApplyWindowInsetsListener(host, null)
                host.setPadding(0, 0, 0, 0)
                it.configureTabInsets()
                main = ActivityMainBinding.inflate(it.layoutInflater)
                it.setContentView(main.root)
                main.bottomNavigation.selectedItemId = R.id.nav_profile
                val profile = Fragment(R.layout.fragment_profile)
                it.supportFragmentManager.beginTransaction().replace(R.id.fragmentContainer, profile).commitNow()
                with(FragmentProfileBinding.bind(profile.requireView())) {
                    tvProfileFullName.text = "Nguyễn Minh An"
                    tvAvatarInitials.text = "NA"
                    tvProfileEmail.text = "review@example.invalid"
                    tvProfileJoinedDate.text = "Tham gia tháng 9, 2026"
                    tvTotalReportsCount.text = "12"
                    tvTotalFeedbacksCount.text = "3"
                }
            }
            capture("profile")
            val name = "Quầy tiếp nhận hồ sơ"
            scenario.onActivity {
                main.bottomNavigation.selectedItemId = R.id.nav_nearby
                val nearby = Fragment(R.layout.fragment_nearby)
                it.supportFragmentManager.beginTransaction().replace(R.id.fragmentContainer, nearby).commitNow()
                val report = LatestReportDto(confirmedCount = 5, estimatedWaitSec = 360,
                    crowdLevel = "MEDIUM", minutesAgo = 2, isStale = false)
                val counter = NearbyLocationItem(id = 1, name = name, categoryName = "Hành chính",
                    distanceKm = 0.35, latestReport = report)
                with(FragmentNearbyBinding.bind(nearby.requireView())) {
                    tvLocationCountHeader.text = "2 quầy"
                    rvNearbyLocations.layoutManager = LinearLayoutManager(it)
                    rvNearbyLocations.adapter = NearbyLocationAdapter {}.apply {
                        submitList(listOf(counter, counter.copy(id = 2, name = "Quầy thanh toán",
                            distanceKm = 0.6, latestReport = report.copy(isStale = true, minutesAgo = 141))))
                    }
                }
            }
            capture("nearby-sample")
            val data = ResolveEstimateData(1, LocationSummaryDto(1, name, "admin", "Hành chính",
                avgServiceSec = 72.0, sampleCount = 12), EstimationDto(5, 5, 360, "MEDIUM"),
                MatchingDto("gps", true, emptyList()))
            val sheet = ConfirmLocationBottomSheet.newInstance(data)
            scenario.onActivity { sheet.showNow(it.supportFragmentManager, "review") }
            capture("confirmation")
            val timer = ActiveWaitDialog.newInstance(1, name, 5, 360)
            scenario.onActivity {
                assertTrue(sheet.requireView().findViewById<View>(R.id.btnStartWaitTimer).isShown)
                sheet.dismissNow()
                timer.showNow(it.supportFragmentManager, "timer")
            }
            capture("timer")
            scenario.onActivity {
                val pause = timer.requireView().findViewById<android.widget.Button>(R.id.btnPauseResumeTimer)
                pause.performClick()
                assertEquals("Tiếp tục", pause.text.toString())
                pause.performClick()
                timer.requireView().findViewById<View>(R.id.btnCancelWaitTimer).performClick()
            }
        }
    }
}
