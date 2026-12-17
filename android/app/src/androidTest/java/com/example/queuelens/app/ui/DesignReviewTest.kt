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

    @Test fun registrationKeyboardAndValidation() {
        ActivityScenario.launch(RegisterActivity::class.java).use { scenario ->
            scenario.onActivity {
                val last = it.findViewById<View>(R.id.etConfirmPassword)
                last.requestFocus()
                last.requestRectangleOnScreen(android.graphics.Rect(0, 0, last.width, last.height), true)
            }
            runner.waitForIdleSync()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.etConfirmPassword))
                .perform(androidx.test.espresso.action.ViewActions.scrollTo(), androidx.test.espresso.action.ViewActions.click())
            Thread.sleep(1200)
            capture("register-keyboard")
            scenario.onActivity {
                val last = it.findViewById<View>(R.id.etConfirmPassword)
                val insets = requireNotNull(ViewCompat.getRootWindowInsets(last))
                val keyboard = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom
                val pos = IntArray(2)
                last.getLocationInWindow(pos)
                assertTrue(pos[1] + last.height <= last.rootView.height - keyboard)
                androidx.core.view.WindowCompat.getInsetsController(it.window, last)
                    .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
                it.findViewById<View>(R.id.btnRegister).performClick()
            }
            capture("validation")
        }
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
            scenario.onActivity {
                val login = ActivityLoginBinding.inflate(it.layoutInflater)
                login.btnFacebookSignIn.visibility = View.VISIBLE
                it.setFormContent(login.root)
            }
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
                    tvProfileJoinedDate.visibility = View.VISIBLE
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
            lateinit var history: com.google.android.material.bottomsheet.BottomSheetDialog
            scenario.onActivity { activity ->
                history = com.google.android.material.bottomsheet.BottomSheetDialog(activity)
                val content = BottomSheetLocationHistoryBinding.inflate(activity.layoutInflater)
                content.tvHistoryLocationName.text = name
                content.tvHistoryLocationMeta.text = "72 giây/người (12 mẫu)"
                val sample = ItemLocationHistoryBinding.inflate(activity.layoutInflater)
                sample.tvHistoryQueueCount.text = "5 người (AI: 5)"
                sample.tvHistoryEstimated.text = "Dự kiến: 6 phút"
                sample.tvHistoryActual.visibility = View.VISIBLE
                sample.tvHistoryActual.text = "Thực tế: 5 phút"
                sample.tvHistoryFooter.text = "Người dùng · 09:12 · 17/12/2026"
                com.example.queuelens.app.utils.FormatUtils.bindCrowdBadge(sample.tvHistoryCrowdBadge, "MEDIUM")
                val parent = content.rvLocationHistory.parent as android.view.ViewGroup
                parent.addView(sample.root)
                history.setContentView(content.root)
                history.show()
            }
            capture("history")
            scenario.onActivity { history.dismiss() }
            val data = ResolveEstimateData(1, LocationSummaryDto(1, name, "admin", "Hành chính",
                avgServiceSec = 72.0, sampleCount = 12), EstimationDto(5, 5, 360, "MEDIUM"),
                MatchingDto("gps", true, emptyList()))
            val sheet = ConfirmLocationBottomSheet.newInstance(data)
            scenario.onActivity { sheet.showNow(it.supportFragmentManager, "review") }
            capture("confirmation")
            scenario.onActivity {
                sheet.requireView().findViewById<View>(R.id.btnToggleOverrideSection).performClick()
            }
            capture("change-counter")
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
