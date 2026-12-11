package com.squeeze.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Brushed steel, light falling from the top left. */
private val Steel = listOf(Color(0xFFE3E8EF), Color(0xFF9AA4B4), Color(0xFFC9D1DD), Color(0xFF7D8798))

/** The same metal in gold, for Pro and records only. */
private val GoldMetal = listOf(Color(0xFFFFF0B8), Color(0xFFE0A93A), Color(0xFFB9841F))

/** The stamped glyph: deep navy on steel, dark brown on gold. */
private val SteelInk = Color(0xFF0A1A3F)
private val GoldInk = Color(0xFF2A1C05)

/**
 * The app's icon: a line icon stamped into a tile of knurled barbell steel, with chalk on it.
 *
 * The tile is drawn, not an image, so it is sharp at every size: a steel gradient, the
 * crossed knurling of a bar's grip in two fine line sets, two soft chalk marks, a bright top
 * edge and a darker bottom one so it reads as a raised plate. The glyph sits in it with a
 * one pixel light edge under it, as if pressed into the metal. [gold] turns the metal gold,
 * for Pro itself and for records.
 */
@Composable
fun PremiumIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 42.dp, gold: Boolean = false, ring: Color? = null) {
    if (ring != null) {
        // A selection ring drawn round the tile with the same curve, a small gap outside it.
        val gap = 3.dp
        val stroke = 2.dp
        Box(
            modifier
                .border(stroke, ring, RoundedCornerShape(size * 0.31f + gap + stroke))
                .padding(gap + stroke),
            contentAlignment = Alignment.Center,
        ) {
            PremiumIcon(icon, Modifier, size, gold, ring = null)
        }
        return
    }
    val shape = RoundedCornerShape(size * 0.31f)
    val ink = if (gold) GoldInk else SteelInk
    Box(
        modifier
            .size(size)
            .shadow(6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.linearGradient(if (gold) GoldMetal else Steel, start = Offset.Zero, end = Offset.Infinite))
            .drawWithCache {
                val step = 4.dp.toPx()
                val hair = 0.8.dp.toPx()
                val dark = Color.Black.copy(alpha = if (gold) 0.15f else 0.19f)
                val light = Color.White.copy(alpha = if (gold) 0.19f else 0.14f)
                val w = this.size.width
                val h = this.size.height
                val chalkA = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(w * 0.3f, h * 0.7f),
                    radius = w * 0.38f,
                )
                val chalkB = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.4f), Color.Transparent),
                    center = Offset(w * 0.76f, h * 0.28f),
                    radius = w * 0.26f,
                )
                onDrawBehind {
                    // The knurling: two crossed sets of fine diagonal lines, like a bar's grip.
                    var x = -h
                    while (x < w) {
                        drawLine(dark, Offset(x, 0f), Offset(x + h, h), hair)
                        drawLine(light, Offset(x, h), Offset(x + h, 0f), hair)
                        x += step
                    }
                    if (!gold) {
                        drawRect(chalkA)
                        drawRect(chalkB)
                    }
                }
            }
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent, Color.Black.copy(alpha = 0.25f))),
                shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // A light edge just under the glyph, then the glyph: stamped into the metal.
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(size * 0.52f).offset(y = 1.dp))
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(size * 0.52f))
    }
}
