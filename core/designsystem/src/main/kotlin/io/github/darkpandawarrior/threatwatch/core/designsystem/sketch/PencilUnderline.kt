package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import kotlinx.coroutines.delay

/**
 * One slow boil tick shared by everything under [ProvideBoil]: the variant (0 until [BOIL_VARIANTS]) advances
 * [BOIL_FPS] times a second, and only while [enabled], the screen is at least STARTED and the OS has not asked
 * for reduced motion. Read the value in a draw block so a tick redraws the pencil marks and recomposes nothing.
 */
@Composable
fun rememberBoilTick(enabled: Boolean = true): State<Int> {
    val reduced = LocalReducedMotion.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = enabled && !reduced && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val tick = remember { mutableIntStateOf(0) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            delay(1000L / BOIL_FPS)
            tick.intValue = (tick.intValue + 1) % BOIL_VARIANTS
        }
    }
    return tick
}

/** The boil a list shares with its cards, so forty pencil marks tick from one loop instead of forty. Null means still. */
val LocalBoil = staticCompositionLocalOf<State<Int>?> { null }

/** Gives every pencil mark under [content] one shared boil (see [rememberBoilTick]). */
@Composable
fun ProvideBoil(content: @Composable () -> Unit) {
    val style = LocalSketchStyle.current
    CompositionLocalProvider(LocalBoil provides rememberBoilTick(style.boil), content = content)
}

/**
 * A pencil rule that draws itself on under a heading the first time the screen shows, then boils gently. Decorative:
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
    val boil = rememberBoilTick(style.boil)
    val pen = remember { RoughPen() }
    Canvas(
        modifier.fillMaxWidth().height(UNDERLINE_HEIGHT).testTag(SketchKind.Ornament.tag).clearAndSetSemantics { },
    ) {
        val width = size.width
        if (width <= 0f) return@Canvas
        pen.color = color
        pen.roughness = style.roughness * 0.6f
        pen.strokeWidth = UNDERLINE_STROKE.toPx()
        pen.variant = boil.value
        roughPathOn(pen, Shapes.Underline, progress.value, Offset(0f, size.height / 2f), width / UNDERLINE_UNITS, color, pen.strokeWidth)
    }
}

private val UNDERLINE_HEIGHT = 10.dp
private val UNDERLINE_STROKE = 2.2.dp
private const val UNDERLINE_UNITS = 300f
private const val UNDERLINE_DELAY_MS = 250L
private const val UNDERLINE_DRAW_MS = 800
