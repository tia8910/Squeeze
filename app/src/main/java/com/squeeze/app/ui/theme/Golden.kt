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
 * The live coach look: deep night blue underneath, the app's own brand blues for every action,
 * and gold only as a thin accent, the way the Orbit's ring uses it.
 */
object Golden {
    val Night = Color(0xFF07101F)
    val Navy = Color(0xFF081C45)
    val Blue = Color(0xFF1768FF)
    val BlueLight = Color(0xFF36A0FF)
    val BlueDeep = Color(0xFF0757EA)
    /** Gold is an accent only: thin rings, eyebrows, the one highlight on a screen. */
    val Gold = Color(0xFFF5C55E)
    val Amber = Color(0xFFF59E0B)
    val Sun = Color(0xFFF97316)
    val GoldSoft = Color(0xFFFDE68A)

    /** The main action: the app's own icon blue gradient. */
    val Action = Brush.linearGradient(0f to BlueLight, 0.32f to Blue, 1f to BlueDeep)

    /** A primary button on a dark photo: brand blue. The light stays in the corner, clear of the white words. */
    val Button = Brush.linearGradient(0f to BlueLight, 0.32f to Blue, 1f to BlueDeep)

    /** Hero cards without video: navy into brand blue, with a faint warm glint. */
    val Card = Brush.linearGradient(listOf(BlueDeep, Navy, Color(0xFF241A0A)))

    /** Over a clip: clear at the top, night blue at the bottom where the words sit. */
    val Scrim = Brush.verticalGradient(
        0f to Night.copy(alpha = 0.25f),
        0.35f to Color.Transparent,
        0.6f to Navy.copy(alpha = 0.35f),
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
