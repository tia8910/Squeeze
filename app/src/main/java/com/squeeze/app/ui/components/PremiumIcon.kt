package com.squeeze.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A line icon on a brand blue tile with a thin gold edge: the app's premium icon, used
 * wherever a feature is named. [gold] turns the tile gold, for Pro itself.
 */
@Composable
fun PremiumIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 42.dp, gold: Boolean = false) {
    val shape = RoundedCornerShape(size * 0.33f)
    Box(
        modifier
            .size(size)
            .shadow(8.dp, shape, ambientColor = Color(0xFF1768FF), spotColor = Color(0xFF1768FF))
            .clip(shape)
            .background(
                if (gold) Brush.linearGradient(listOf(Color(0xFFF5C55E), Color(0xFF9C6B12)))
                else Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF081C45))),
            )
            .border(1.dp, Color(0x8CF5C55E), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (gold) Color(0xFF1A1408) else Color.White, modifier = Modifier.size(size * 0.5f))
    }
}
