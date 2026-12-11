package com.squeeze.app.ui.scan

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * Camera permission for a camera screen, with a way out after a permanent "Don't allow".
 *
 * Android stops showing its dialog after the second refusal, and asking again then returns
 * false at once, so a plain "Allow camera" button does nothing. Once that has happened,
 * [request] opens the app's settings page instead, and coming back with the camera allowed
 * carries straight on.
 */
class CameraAccess internal constructor(granted: Boolean) {
    /** The camera may be used. */
    var granted by mutableStateOf(granted)
        internal set

    /** Android will not ask again; only the settings page can allow the camera now. */
    var blocked by mutableStateOf(false)
        internal set

    internal var onRequest: () -> Unit = {}

    /** Asks for the camera, or opens the settings page when Android will not ask. */
    fun request() = onRequest()
}

/**
 * @param onGranted runs when the camera becomes allowed through [CameraAccess.request], or is
 *   already allowed when it is called
 */
@Composable
fun rememberCameraAccess(onGranted: () -> Unit = {}): CameraAccess {
    val context = LocalContext.current
    val access = remember { CameraAccess(context.hasCamera()) }
    val latestOnGranted by rememberUpdatedState(onGranted)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        access.granted = ok
        val activity = context.findActivityOrNull()
        access.blocked = !ok && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        if (ok) latestOnGranted()
    }

    access.onRequest = {
        when {
            access.granted -> latestOnGranted()
            access.blocked -> runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            else -> launcher.launch(Manifest.permission.CAMERA)
        }
    }

    // Back from the settings page: pick up a change made there.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = context.hasCamera()
                access.granted = now
                if (now) access.blocked = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return access
}

/** The words for a camera button: "Open settings" once Android will no longer ask. */
fun CameraAccess.buttonLabel(ask: String = "Allow camera"): String = if (blocked) "Open settings" else ask

private fun Context.hasCamera(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivityOrNull(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
