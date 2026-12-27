package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/** Une latte qui passe, tant qu'on ignore combien de temps il reste. */
@Composable
fun Waiting(modifier: Modifier) {
    val progress by rememberInfiniteTransition().animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)))
    Canvas(modifier.clipToBounds()) {
        val width = size.width * .3f
        drawRect(
            Color(0xFFC08F3C), Offset((size.width + width) * progress - width, 0f), Size(width, size.height))
    }
}
