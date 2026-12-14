package com.squeeze.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import kotlinx.coroutines.delay

/**
 * Physical confirmation for the moments that matter: a set logged, a meal ticked, a photo taken.
 * Haptics only, never a sound; they follow the phone's own touch feedback setting.
 */
object Haptics {
    /** A light tick: a stepper, a chip, a glass of water. */
    fun tick(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A firm confirmation: a set logged, a meal ticked, a scan photo, a workout finished. */
    fun confirm(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(type)
    }

    /** Something was taken away: a set removed, a check-in deleted. */
    fun reject(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(type)
    }
}

/** [Haptics] bound to the current view, for use in click handlers. */
@Stable
class HapticsHandle internal constructor(private val view: View) {
    fun tick() = Haptics.tick(view)
    fun confirm() = Haptics.confirm(view)
    fun reject() = Haptics.reject(view)
}

@Composable
fun rememberHaptics(): HapticsHandle {
    val view = LocalView.current
    return remember(view) { HapticsHandle(view) }
}

/** One short confirmation line, with an optional action such as Undo. */
class Notice internal constructor(
    val text: String,
    val action: String?,
    val onAction: (() -> Unit)?,
    /** Runs once when the notice leaves without its action being tapped. */
    val onExpire: (() -> Unit)?,
    internal val id: Long,
)

/**
 * The app's one confirmation surface: a calm pill that rises above the bottom of the screen for a
 * few seconds. A new notice replaces the one showing (whose [Notice.onExpire] runs first).
 */
@Stable
class NoticeState {
    var current by mutableStateOf<Notice?>(null)
        private set
    private var next = 0L

    /** Shows [text]; with [action], a button such as Undo that calls [onAction]. */
    fun show(text: String, action: String? = null, onAction: (() -> Unit)? = null, onExpire: (() -> Unit)? = null) {
        current?.onExpire?.invoke()
        current = Notice(text, action, onAction, onExpire, next++)
    }

    internal fun expire(notice: Notice) {
        if (current?.id != notice.id) return
        current = null
        notice.onExpire?.invoke()
    }

    internal fun act(notice: Notice) {
        if (current?.id != notice.id) return
        current = null
        notice.onAction?.invoke()
    }
}

/**
 * The notice state for the whole app, provided in SqueezeApp. Screens outside it get a state
 * with no host: a show() there simply runs its expiry and nothing is drawn.
 */
val LocalNotice = staticCompositionLocalOf { NoticeState() }

/** Draws [state]'s notice at the bottom of its parent Box. */
@Composable
fun NoticeHost(state: NoticeState, modifier: Modifier = Modifier) {
    val notice = state.current
    LaunchedEffect(notice?.id) {
        val shown = notice ?: return@LaunchedEffect
        delay(if (shown.action != null) 5_000L else 2_800L)
        state.expire(shown)
    }
    // Held (not state) so the pill can fade out with its last text.
    val lastHolder = remember { arrayOfNulls<Notice>(1) }
    if (notice != null) lastHolder[0] = notice
    val last = lastHolder[0]
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 2 },
        ) {
            val shown = notice ?: last ?: return@AnimatedVisibility
            Row(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(SqueezeShape.Pill)
                    .background(Brand.Navy)
                    .border(1.dp, Color(0x2936A0FF), SqueezeShape.Pill)
                    .heightIn(min = 52.dp)
                    .padding(start = 20.dp, end = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    shown.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                shown.action?.let { label ->
                    Box(
                        Modifier
                            .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                            .clip(SqueezeShape.Pill)
                            .clickable(role = Role.Button) { state.act(shown) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Brand.BlueLight, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (shown.action == null) Box(Modifier.padding(end = 14.dp))
            }
        }
    }
}
