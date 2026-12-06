package com.squeeze.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Blocks screenshots, screen recording and the recent-apps thumbnail while a screen that shows
 * a body photo is on screen, whatever the user chose for the rest of the app.
 *
 * Counted, so two photo screens overlapping during a navigation fade do not clear the flag
 * early, and the flag is only cleared at the end when it was not already set by the user's
 * own "block screenshots" setting.
 */
@Composable
fun SecureScreen() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        SecureWindow.enter(activity)
        onDispose { SecureWindow.leave(activity) }
    }
}

private object SecureWindow {
    private var count = 0
    private var setBefore = false

    fun enter(activity: Activity) {
        val window = activity.window ?: return
        if (count == 0) {
            setBefore = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        }
        count++
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun leave(activity: Activity) {
        if (count > 0) count--
        if (count == 0 && !setBefore) {
            activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
