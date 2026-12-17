package com.example.queuelens.app.ui.main

import android.content.Intent
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.queuelens.app.R
import com.example.queuelens.app.databinding.ActivityMainBinding
import com.example.queuelens.app.ui.applyScreenInsets
import com.example.queuelens.app.ui.auth.LoginActivity
import com.example.queuelens.app.ui.nearby.NearbyFragment
import com.example.queuelens.app.ui.profile.ProfileFragment
import com.example.queuelens.app.ui.scanner.ScannerFragment
import com.example.queuelens.app.utils.SessionManager

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sessionManager = SessionManager(this)
        if (!sessionManager.isLoggedIn()) {
            navigateToLogin()
            return
        }

        configureTabInsets()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Material navigation already includes the system bar. Only add the uncovered IME height.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            root.setPadding(0, 0, 0, (keyboard - nav).coerceAtLeast(0))
            insets
        }

        setupBottomNavigation()

        if (savedInstanceState == null) {
            switchFragment(ScannerFragment())
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemReselectedListener { /* Keep the current analysis. */ }
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val selectedFragment: Fragment = when (item.itemId) {
                R.id.nav_scanner -> supportFragmentManager.findFragmentByTag("scanner") ?: ScannerFragment()
                R.id.nav_nearby -> NearbyFragment()
                R.id.nav_profile -> ProfileFragment()
                else -> return@setOnItemSelectedListener false
            }
            switchFragment(selectedFragment)
            true
        }
    }

    private fun switchFragment(fragment: Fragment) {
        val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
        if (current === fragment) return
        val transaction = supportFragmentManager.beginTransaction()
        // Keep the photo session, but release the view, camera and inference resources.
        if (current is ScannerFragment && current.hasSelectedPhoto) transaction.detach(current)
        else if (current != null) transaction.remove(current)
        if (fragment.isDetached) transaction.attach(fragment)
        else transaction.add(R.id.fragmentContainer, fragment, if (fragment is ScannerFragment) "scanner" else null)
        transaction.commitNow()
    }

    //Cho phép các Fragment con chuyển sang tab "Lân cận" sau khi chốt xong kết quả quét
    fun openNearbyTab() {
        binding.bottomNavigation.selectedItemId = R.id.nav_nearby
    }

    fun navigateToLogin() {
        sessionManager.clearSession()
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

internal fun AppCompatActivity.configureTabInsets() {
    enableEdgeToEdge()
    supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
            if (f.id != R.id.fragmentContainer) return
            val scanner = f is ScannerFragment
            val nav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
            val bg = getColor(if (scanner) R.color.roast else R.color.surface)
            nav.setBackgroundColor(bg)
            val tint = AppCompatResources.getColorStateList(this@configureTabInsets,
                if (scanner) R.color.nav_dark else R.color.nav_tint)
            nav.itemIconTintList = tint
            nav.itemTextColor = tint
            nav.itemActiveIndicatorColor = android.content.res.ColorStateList.valueOf(
                getColor(if (scanner) R.color.scan_tool else R.color.tonal))
            findViewById<View>(R.id.dividerBottomNav).setBackgroundColor(
                getColor(if (scanner) R.color.scan_tool else R.color.divider))
            WindowCompat.getInsetsController(window, v).apply {
                isAppearanceLightStatusBars = !scanner && ColorUtils.calculateLuminance(getColor(R.color.canvas)) > .5
                isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(bg) > .5
            }
            // Scanner draws under the bars and applies insets just to its controls.
            if (!scanner) v.applyScreenInsets(aboveBottomBar = true)
        }
    }, false)
}
