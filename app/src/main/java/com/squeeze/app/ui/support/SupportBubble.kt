package com.squeeze.app.ui.support

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.squeeze.app.data.SupportInbox
import com.squeeze.app.data.SupportStore
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.LineIcons
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The way to help, above the bar on every screen that has it, for Pro members. It can be dragged
 * off whatever it covers: let go and it rests at the nearer side, where it stays next time too.
 */
@Composable
fun SupportBubble(onClick: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE) }
    val screen = LocalConfiguration.current
    val density = LocalDensity.current
    // It starts at the end side, so the other side lies to the left, or to the right in Arabic.
    val toward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val across = with(density) { (screen.screenWidthDp.dp - SIZE - 32.dp).toPx() }.coerceAtLeast(0f)
    val highest = with(density) { (screen.screenHeightDp.dp * 0.55f).toPx() }
    var x by remember(across, toward) { mutableFloatStateOf(if (prefs.getBoolean(FAR, false)) across * toward else 0f) }
    var up by remember(highest) { mutableFloatStateOf(highest * prefs.getFloat(UP, 0f).coerceIn(0f, 1f)) }
    val news by SupportStore.news.collectAsStateWithLifecycle()
    val label = tr(if (news) "Help and support, new reply" else "Help and support")
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                SupportInbox.look(context)
                delay(SupportInbox.EVERY_MS)
            }
        }
    }
    Box(
        Modifier
            .absoluteOffset { IntOffset(x.roundToInt(), -up.roundToInt()) }
            .pointerInput(across, highest, toward) {
                detectDragGestures(
                    onDragEnd = {
                        val far = abs(x) > across / 2
                        x = if (far) across * toward else 0f
                        prefs.edit().putBoolean(FAR, far).putFloat(UP, if (highest > 0f) up / highest else 0f).apply()
                    },
                ) { change, by ->
                    change.consume()
                    x = if (toward < 0) (x + by.x).coerceIn(-across, 0f) else (x + by.x).coerceIn(0f, across)
                    up = (up - by.y).coerceIn(0f, highest)
                }
            }
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF))))
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .size(SIZE),
        contentAlignment = Alignment.Center,
    ) {
        Icon(LineIcons.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        // The team answered.
        if (news) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(13.dp).background(Color(0xFFE5484D), CircleShape).border(2.dp, Color.White, CircleShape))
    }
}

private val SIZE = 52.dp
private const val FAR = "help_far_side"
private const val UP = "help_up"
