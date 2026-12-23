package com.squeeze.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The small signs on buttons and lists: close, tick, play. Drawn, not typed. A typed symbol comes
 * from whichever font the phone has, so it sits off centre and looks different on every phone.
 */
object Marks {
    val Close get() = Icons.Rounded.Close
    val Tick get() = Icons.Rounded.Check
    val Play get() = Icons.Rounded.PlayArrow
    val Pause get() = Icons.Rounded.Pause
    val Swap get() = Icons.Rounded.SwapHoriz
    val Again get() = Icons.Rounded.Replay
    val Erase get() = Icons.AutoMirrored.Rounded.Backspace
    val Music get() = Icons.Rounded.MusicNote
    val Mute get() = Icons.AutoMirrored.Rounded.VolumeOff
    val Sun get() = Icons.Rounded.WbSunny
}

/** One of [Marks]. Whatever it does is said by the button round it, so it has no name of its own. */
@Composable
fun Mark(icon: ImageVector, tint: Color = LocalContentColor.current, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** The arrow on something that unfolds. It turns over as it opens. */
@Composable
fun FoldArrow(open: Boolean, tint: Color = LocalContentColor.current, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (open) 180f else 0f, if (rememberReduceMotion()) snap() else tween(260), label = "fold")
    Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = tint, modifier = modifier.size(size).graphicsLayer { rotationZ = turn })
}

/**
 * Text that must stay on one line in a fixed space, such as a tab: it grows with the phone's text
 * size up to [most] times, then stops, so its last letters are not cut off.
 */
@Composable
fun tabSize(sp: Float, most: Float = 1.1f): androidx.compose.ui.unit.TextUnit {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return (sp * minOf(1f, most / scale)).sp
}
