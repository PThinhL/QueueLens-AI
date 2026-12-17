package com.example.queuelens.app.ui

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach

/** Main tabs end above the Material navigation bar. Standalone forms own their bottom inset. */
internal fun View.applyScreenInsets(aboveBottomBar: Boolean, onTopInset: (Int) -> Unit = {}) {
    val left = paddingLeft
    val top = paddingTop
    val right = paddingRight
    val bottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val lower = if (aboveBottomBar) 0 else maxOf(safe.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
        view.setPadding(left + safe.left, top + safe.top, right + safe.right, bottom + lower)
        onTopInset(safe.top)
        insets
    }
    doOnAttach { ViewCompat.requestApplyInsets(it) }
}

internal fun ComponentActivity.setFormContent(form: View) {
    enableEdgeToEdge()
    setContentView(form)
    val light = (form.background as? ColorDrawable)?.let { ColorUtils.calculateLuminance(it.color) > .5 }
        ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES)
    WindowCompat.getInsetsController(window, form).apply {
        isAppearanceLightStatusBars = light
        isAppearanceLightNavigationBars = light
    }
    // Resize the ScrollView's viewport when the IME opens. Padding the scroll
    // content alone leaves the focused field behind the keyboard on short screens.
    val host = findViewById<View>(android.R.id.content)
    (form.background as? ColorDrawable)?.let { host.setBackgroundColor(it.color) }
    host.setPadding(0, 0, 0, 0)
    host.applyScreenInsets(aboveBottomBar = false)
}
