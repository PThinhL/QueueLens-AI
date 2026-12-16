package com.example.queuelens.app.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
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

        setupBottomNavigation()

        if (savedInstanceState == null) {
            switchFragment(ScannerFragment())
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemReselectedListener { /* Keep the current analysis. */ }
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val selectedFragment: Fragment = when (item.itemId) {
                R.id.nav_scanner -> ScannerFragment()
                R.id.nav_nearby -> NearbyFragment()
                R.id.nav_profile -> ProfileFragment()
                else -> return@setOnItemSelectedListener false
            }
            switchFragment(selectedFragment)
            true
        }
    }

    private fun switchFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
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
            WindowCompat.getInsetsController(window, v).apply {
                isAppearanceLightStatusBars = !scanner
                isAppearanceLightNavigationBars = true
            }
            // Scanner draws under the bars and applies insets just to its controls.
            if (!scanner) v.applyScreenInsets(aboveBottomBar = true)
        }
    }, false)
}
