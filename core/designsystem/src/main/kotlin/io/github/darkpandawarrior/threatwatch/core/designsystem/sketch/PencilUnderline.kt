package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import kotlinx.coroutines.delay

/**
 * A pencil rule that draws itself on under a heading the first time the screen shows, then stays still. Decorative:
 * hidden from TalkBack, and under reduced motion it is simply there, still. [key] names the heading, so each one
 * draws on once per screen instance and not again when you come back to it.
 */
@Composable
fun PencilUnderline(
    key: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = LocalReducedMotion.current
    val style = LocalSketchStyle.current
    var drawn by rememberSaveable(key) { mutableStateOf(false) }
    val progress = remember { Animatable(if (reduced || drawn) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced || drawn) {
            progress.snapTo(1f)
        } else {
            delay(UNDERLINE_DELAY_MS)
            progress.animateTo(1f, tween(UNDERLINE_DRAW_MS, easing = FastOutSlowInEasing))
        }
        drawn = true
    }
    val pen = remember { RoughPen() }
    Canvas(
        modifier.fillMaxWidth().height(UNDERLINE_HEIGHT).testTag(SketchKind.Ornament.tag).clearAndSetSemantics { },
    ) {
        val width = size.width
        if (width <= 0f) return@Canvas
        pen.color = color
        pen.roughness = style.roughness * 0.6f
        pen.strokeWidth = UNDERLINE_STROKE.toPx()
        roughPathOn(pen, Shapes.Underline, progress.value, Offset(0f, size.height / 2f), width / UNDERLINE_UNITS, color, pen.strokeWidth)
    }
}

private val UNDERLINE_HEIGHT = 10.dp
private val UNDERLINE_STROKE = 2.2.dp
private const val UNDERLINE_UNITS = 300f
private const val UNDERLINE_DELAY_MS = 250L
private const val UNDERLINE_DRAW_MS = 800
