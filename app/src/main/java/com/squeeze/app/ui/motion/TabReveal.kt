package com.squeeze.app.ui.motion

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/** How long a tab takes to open out of the steel plate. */
const val TAB_REVEAL_MS = 460

/**
 * A tab's screen, opening as a growing circle out of the steel plate at the foot of the screen,
 * over the tab it replaces. Only when [on] as it arrives; otherwise it simply shows.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AnimatedContentScope.TabReveal(on: Boolean, content: @Composable () -> Unit) {
    val open = remember { on }
    val grown by transition.animateFloat(
        transitionSpec = { tween(TAB_REVEAL_MS, easing = CubicBezierEasing(0.5f, 0f, 0.15f, 1f)) },
        label = "tab reveal",
    ) { state -> if (open && state == EnterExitState.PreEnter) 0f else 1f }
    val ground = MaterialTheme.colorScheme.background
    val path = remember { Path() }
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                val g = grown
                if (g >= 1f) {
                    drawContent()
                    return@drawWithContent
                }
                val from = Offset(size.width / 2, size.height + 40.dp.toPx())
                val r = 36.dp.toPx() + (hypot(size.width / 2, from.y) - 36.dp.toPx()) * g
                path.rewind()
                path.addOval(Rect(from, r))
                // The page has no ground of its own, only the living background far behind it, so
                // it borrows a plain one while the tab it covers is still there.
                clipPath(path) {
                    drawRect(ground)
                    this@drawWithContent.drawContent()
                }
            },
    ) { content() }
}
