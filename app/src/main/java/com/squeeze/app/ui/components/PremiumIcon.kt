package com.squeeze.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The app's icon: a 3D object on a tile of machined steel (see [SteelTile]). [gold] turns the
 * metal gold, for Pro itself and for records. [ring] marks the one that is selected.
 */
@Composable
fun PremiumIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 42.dp, gold: Boolean = false, ring: Color? = null) {
    if (ring == null) {
        SteelTile(icon, size, gold, modifier)
        return
    }
    // A selection ring drawn round the tile with the same curve, a small gap outside it.
    val gap = 3.dp
    val stroke = 2.dp
    Box(
        modifier
            .border(stroke, ring, RoundedCornerShape(size * 0.31f + gap + stroke))
            .padding(gap + stroke),
        contentAlignment = Alignment.Center,
    ) { SteelTile(icon, size, gold) }
}
