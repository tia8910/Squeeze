package com.squeeze.app.ui.form

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.i18n.Text

/**
 * The camera permission for a live camera screen: whether it is granted, whether Android will
 * still ask (after "Don't ask again" it will not), and the two ways out: ask, or open the app's
 * settings page. Coming back from settings with the camera allowed just works.
 */
class CameraAccess internal constructor(
    val allowed: Boolean,
    val blocked: Boolean,
    val ask: () -> Unit,
    val openSettings: () -> Unit,
)

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

private fun granted(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** The camera permission, asked once when the screen opens when [askOnStart]. */
@Composable
fun rememberCameraAccess(askOnStart: Boolean = true): CameraAccess {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(granted(context)) }
    var blocked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        val activity = context.activity()
        // Denied and Android will not show its question again: only settings can allow it now.
        blocked = !ok && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) { if (askOnStart && !allowed) launcher.launch(Manifest.permission.CAMERA) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = granted(context)
                if (allowed) blocked = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    return CameraAccess(
        allowed = allowed,
        blocked = blocked,
        ask = { launcher.launch(Manifest.permission.CAMERA) },
        openSettings = {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
    )
}

/**
 * What a camera screen shows without the camera: the reason in one line and a button that
 * works, asking again, or opening settings once Android no longer asks.
 */
@Composable
fun CameraDenied(access: CameraAccess, message: String, modifier: Modifier = Modifier, textColor: Color = Color.White) {
    Column(
        modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(message, color = textColor, textAlign = TextAlign.Center)
        if (access.blocked) {
            Text("Allow the camera in Settings, under Permissions.", color = textColor.copy(alpha = 0.8f), textAlign = TextAlign.Center)
            PrimaryButton(text = "Open settings", onClick = access.openSettings)
        } else {
            PrimaryButton(text = "Allow camera", onClick = access.ask)
        }
    }
}
