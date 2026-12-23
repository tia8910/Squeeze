package com.squeeze.app.ui.form

import android.content.Context
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.squeeze.app.data.CrashNote
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Opening the phone's camera, which can fail on any phone: another app holds it, or the camera
 * service has stopped. The failure is a state the screen shows, with a way to try again. It used
 * to be thrown on the main thread, and that closed the app.
 */
@Stable
class CameraStart {
    /** The camera did not open. */
    var down by mutableStateOf(false)
        private set

    /** Goes up when the person asks to try again: the effect that opens the camera is keyed on it. */
    var tries by mutableIntStateOf(0)
        private set

    fun again() {
        down = false
        tries++
    }

    /** The camera, or null when it did not open. Then [down] is set and the reason noted. */
    suspend fun open(context: Context): ProcessCameraProvider? {
        val opened = cameraProvider(context)
        opened.exceptionOrNull()?.let { CrashNote.write(context, "The camera did not open", it) }
        down = opened.isFailure
        return opened.getOrNull()
    }
}

private suspend fun cameraProvider(context: Context): Result<ProcessCameraProvider> = suspendCancellableCoroutine { cont ->
    // Both the asking and the answer can fail, and an error in the listener has nobody to catch it.
    runCatching {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                val answer = runCatching { future.get() }
                if (cont.isActive) cont.resume(answer)
            },
            ContextCompat.getMainExecutor(context),
        )
    }.onFailure { if (cont.isActive) cont.resume(Result.failure(it)) }
}

/** Shown over the empty picture while the camera is [CameraStart.down]. */
@Composable
fun CameraDown(start: CameraStart, modifier: Modifier = Modifier) {
    if (!start.down) return
    Column(
        modifier.padding(24.dp).clip(SqueezeShape.Panel).background(Color(0xE6050B18)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("The camera did not open. Close other apps that use it and try again.", color = Color.White, textAlign = TextAlign.Center)
        Text("If it still does not open, close Squeeze and open it again.", color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
        PrimaryButton(text = "Try again", onClick = start::again)
    }
}
