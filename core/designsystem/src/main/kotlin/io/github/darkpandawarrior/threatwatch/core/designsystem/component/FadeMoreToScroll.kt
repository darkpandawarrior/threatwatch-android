package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val FADE = 32.dp

/**
 * Fades the end of a sideways row while there is more to scroll to, so a cut word reads as "there is more". Put it
 * before `horizontalScroll`, with the same [scroll].
 */
fun Modifier.fadeMoreToScroll(scroll: ScrollState): Modifier =
    // Its own layer, so the fade erases the row and not what is behind it.
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (scroll.canScrollForward) {
                val fade = FADE.toPx()
                val rtl = layoutDirection == LayoutDirection.Rtl
                val solid = if (rtl) fade else size.width - fade
                val clear = if (rtl) 0f else size.width
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = solid, endX = clear),
                    topLeft = Offset(minOf(solid, clear), 0f),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
