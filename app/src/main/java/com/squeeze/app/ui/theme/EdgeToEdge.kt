package com.squeeze.app.ui.theme

import android.app.Activity
import androidx.core.view.WindowCompat

/**
 * Draws the app behind the status and navigation bars on every Android version.
 *
 * The bars are made transparent by the theme (statusBarColor, navigationBarColor and the
 * cutout mode are theme attributes), so this only lays the window out behind them and picks
 * light or dark bar icons. It replaces androidx's enableEdgeToEdge, which sets the bar
 * colours and the cutout mode from code with calls Android 15 deprecates.
 */
fun Activity.drawEdgeToEdge(darkBars: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !darkBars
        isAppearanceLightNavigationBars = !darkBars
    }
}
