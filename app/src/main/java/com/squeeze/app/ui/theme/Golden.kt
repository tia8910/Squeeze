package com.squeeze.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.squeeze.app.ui.components.CoachClip

/**
 * Golden hour: the look taken from the coach clips, shot in a park at sunset. Deep night blue
 * underneath, the app's own blue for structure, and gold for what matters most: the main
 * action, today's headline, the selected tab. The two are mixed in one gradient wherever the
 * app wants to say "this is the thing to tap".
 */
object Golden {
    val Night = Color(0xFF070C1A)
    val Navy = Color(0xFF0E1A33)
    val Blue = Color(0xFF36A0FF)
    val BlueDeep = Color(0xFF1D4ED8)
    val Gold = Color(0xFFFBBF24)
    val Amber = Color(0xFFF59E0B)
    val Sun = Color(0xFFF97316)
    val GoldSoft = Color(0xFFFDE68A)

    /** The main action: gold into blue. */
    val Action = Brush.linearGradient(listOf(Gold, Amber, Blue))

    /** A warm button, gold into orange, for a primary tap on a dark photo. */
    val Button = Brush.linearGradient(listOf(Gold, Sun))

    /** Hero cards without video: night blue with a sunset glow in the corner. */
    val Card = Brush.linearGradient(listOf(BlueDeep, Navy, Color(0xFF3A2208)))

    /** Over a clip: clear at the top, night blue at the bottom where the words sit. */
    val Scrim = Brush.verticalGradient(
        0f to Night.copy(alpha = 0.25f),
        0.35f to Color.Transparent,
        0.6f to Night.copy(alpha = 0.35f),
        1f to Night.copy(alpha = 0.92f),
    )
}

/** A coach clip as a card's background, with the scrim that keeps text on it readable. */
@Composable
fun VideoBackdrop(@RawRes clip: Int, modifier: Modifier = Modifier, @DrawableRes poster: Int? = null) {
    Box(modifier) {
        CoachClip(clip, Modifier.fillMaxSize(), poster = poster)
        Box(Modifier.fillMaxSize().background(Golden.Scrim))
    }
}
