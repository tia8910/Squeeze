package com.squeeze.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Keeps the recent apps preview blank while a screen that shows a body photo is open.
 *
 * Screenshots of these screens are the user's to take, like everywhere else, unless they turned
 * "Allow screenshots" off. The preview is different: Android makes it without being asked, and it
 * is seen by whoever is next to the phone. Android 13 and later can blank it on its own.
 */
@Composable
fun PhotoScreen() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        RecentsPreview.enter(activity)
        onDispose { RecentsPreview.leave(activity) }
    }
}

/** The one place that decides whether Android may draw the app in the recent apps list. */
object RecentsPreview {
    /** Counted, so two photo screens overlapping in a navigation fade do not end it early. */
    private var photos = 0
    private var locked = false

    /** With the app lock on, the preview stays blank on every screen. */
    fun lock(activity: Activity, on: Boolean) {
        locked = on
        apply(activity)
    }

    internal fun enter(activity: Activity) {
        photos++
        apply(activity)
    }

    internal fun leave(activity: Activity) {
        if (photos > 0) photos--
        apply(activity)
    }

    private fun apply(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!locked && photos == 0)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
