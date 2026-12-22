package com.squeeze.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/**
 * The coach doing one exercise, on a loop: the start of the move fading into the end and back,
 * or for a hold, the one position with a slow push in. Two small stills instead of a video keep
 * the app light while still showing the whole movement.
 *
 * Returns false when there is no demo for [name], so the caller can show something else.
 */
@Composable
fun ExerciseDemo(name: String, modifier: Modifier = Modifier): Boolean {
    val frames = DemoFrames.forName(name) ?: return false
    val loop = rememberInfiniteTransition(label = "demo")
    Box(modifier.clipToBounds()) {
        val end = frames.second
        if (end == null) {
            val zoom = loop.animateFloat(1f, 1.08f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
            Image(
                painterResource(frames.first),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
            )
        } else {
            // Hold the start, fade to the end, hold it, fade back: a rep you can read.
            val mix = loop.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    keyframes {
                        durationMillis = 2600
                        0f at 0
                        0f at 700
                        1f at 1200
                        1f at 1900
                        0f at 2400
                    },
                ),
                label = "rep",
            )
            Image(painterResource(frames.first), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Image(painterResource(end), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(mix.value))
        }
    }
    return true
}

/** True when there is a demo of [name] to show. */
fun hasDemo(name: String): Boolean = DemoFrames.forName(name) != null
