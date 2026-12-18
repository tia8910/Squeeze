package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/**
 * Sinks to [pressedScale] under the finger and springs back on release. Pass the same
 * [source] the clickable or button uses. The scale is applied in the layer only, so pressing
 * never recomposes the content.
 */
fun Modifier.pressSpring(source: MutableInteractionSource, pressedScale: Float = 0.97f): Modifier = composed {
    val reduce = rememberReducedMotion()
    val pressed by source.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed, reduce) {
        if (reduce) scale.snapTo(1f) else scale.animateTo(if (pressed) pressedScale else 1f, MotionSpec.pressSpring())
    }
    graphicsLayer {
        val s = scale.value
        scaleX = s
        scaleY = s
    }
}

/**
 * A clickable that also sinks under the finger: [pressSpring] plus the theme's ripple
 * (LocalIndication), sharing one interaction source.
 *
 * The scale only moves what comes after it in the chain, so put this BEFORE the card's
 * background and pass the card's [shape]: it clips there, keeping the ripple inside the
 * corners, and the whole card sinks.
 */
fun Modifier.pressClickable(
    enabled: Boolean = true,
    role: Role? = null,
    pressedScale: Float = 0.97f,
    shape: Shape? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    this
        .pressSpring(source, pressedScale)
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .clickable(
            interactionSource = source,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}
