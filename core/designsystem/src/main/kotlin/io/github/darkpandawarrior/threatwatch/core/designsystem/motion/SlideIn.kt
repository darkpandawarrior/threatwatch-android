package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer

private const val ARRIVE_MS = 2_400
private const val SLIDE_SHARE = 4f

/** A row that has just arrived: it slides down into place and glows while the glow fades. [onDone] ends it. */
@Composable
fun Modifier.slideInOnArrival(
    arrived: Boolean,
    onDone: () -> Unit,
): Modifier {
    if (!arrived || LocalReducedMotion.current) return this
    val progress = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(ARRIVE_MS, easing = LinearEasing))
        done()
    }
    val glow = MaterialTheme.colorScheme.primaryContainer
    return graphicsLayer {
        val slide = (progress.value * SLIDE_SHARE).coerceAtMost(1f)
        translationY = -(1f - slide) * size.height / 2f
        alpha = slide
    }.drawBehind { drawRect(glow.copy(alpha = 1f - progress.value)) }
}
