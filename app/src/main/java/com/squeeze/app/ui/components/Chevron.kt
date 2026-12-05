package com.squeeze.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The "goes somewhere" arrow. It points the reading way, so it flips in Arabic. */
@Composable
fun Chevron(tint: Color = LocalContentColor.current, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** A back arrow that flips in Arabic. */
@Composable
fun BackArrow(tint: Color = LocalContentColor.current, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = tint, modifier = modifier.size(size))
}
