package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Springy press feedback: scales to [pressedScale] while [interactionSource] is pressed. Flat under reduced motion. */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val reduced = LocalReducedMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) pressedScale else 1f,
        animationSpec = motionSpatialSpring(reduced, MotionTokens.Spring.SPATIAL_FAST_DAMPING, MotionTokens.Spring.SPATIAL_FAST_STIFFNESS),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * A highlight band sweeping across whatever this is applied to (1.2 s loop). Drawn over the content, so
 * apply it to a placeholder shape. Static under reduced motion.
 */
@Composable
fun Modifier.shimmer(highlight: Color = Color.White.copy(alpha = 0.10f)): Modifier {
    if (LocalReducedMotion.current) return this
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress",
    )
    return drawWithContent {
        drawContent()
        val w = size.width
        val x = -w + progress * 2f * w
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                start = Offset(x, 0f),
                end = Offset(x + w, size.height),
            ),
        )
    }
}

/**
 * Fade and rise on first appearance, delayed by [index] so a list reveals top to bottom. Only the first
 * [MAX_STAGGERED] items stagger (items past the first screen would animate while already visible), and an
 * item that has played does not replay when scrolled out and back (state survives in `rememberSaveable`).
 */
@Composable
fun Modifier.staggeredEnter(
    index: Int,
    stepMs: Long = STAGGER_STEP_MS,
): Modifier {
    val reduced = LocalReducedMotion.current
    var played by rememberSaveable { mutableStateOf(false) }
    val skip = reduced || played || index >= MAX_STAGGERED
    val progress = remember { Animatable(if (skip) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!skip) {
            delay(index * stepMs)
            progress.animateTo(1f, spring(MotionTokens.Spring.SPATIAL_DEFAULT_DAMPING, MotionTokens.Spring.SPATIAL_DEFAULT_STIFFNESS))
        }
        played = true
    }
    val rise = with(LocalDensity.current) { RISE_DP.dp.toPx() }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * rise
    }
}

private const val SHIMMER_MS = 1200
private const val MAX_STAGGERED = 8
private const val STAGGER_STEP_MS = 70L
private const val RISE_DP = 32
