package com.squeeze.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.scan.LightKind
import com.squeeze.core.scan.LightReading

/** The light meter on a camera screen: how much light there is, and what is wrong with it. */
@Composable
fun LightChip(light: LightReading?, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(
        when (light?.kind) {
            null -> Color(0xFFC9D6F0)
            LightKind.GOOD -> Color(0xFF4ADE80)
            LightKind.DARK, LightKind.BEHIND, LightKind.GLARE -> Color(0xFFFF9B9B)
            else -> Color(0xFFFDBA74)
        },
        label = "light",
    )
    Row(
        modifier.semantics(mergeDescendants = true) {}.clip(SqueezeShape.Pill).background(Color(0xB307101F))
            .border(1.dp, tint.copy(alpha = 0.55f), SqueezeShape.Pill).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(Icons.Rounded.LightMode, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            light?.kind?.label ?: "Checking the light",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier.width(3.dp).height((5 + i * 2).dp).clip(SqueezeShape.Pill)
                        .background(if (i < (light?.bars ?: 0)) tint else Color.White.copy(alpha = 0.25f)),
                )
            }
        }
    }
}
