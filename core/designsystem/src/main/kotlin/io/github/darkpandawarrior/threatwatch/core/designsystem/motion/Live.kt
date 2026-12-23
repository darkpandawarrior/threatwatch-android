package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SKETCH_PLAY_MS
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.rememberSketchClock

/**
 * A 0..1 phase that restarts every 1.4 s, on the clock the scenes use, so it updates no oftener and comes to rest
 * when they do. 0 at rest and under reduced motion. Read it in a draw block, never in composition.
 */
@Composable
internal fun rememberHeartbeat(): State<Float> {
    if (LocalReducedMotion.current) return remember { mutableFloatStateOf(0f) }
    val clock = rememberSketchClock(boil = false)
    return remember(clock) {
        derivedStateOf {
            if (clock.timeMs >= SKETCH_PLAY_MS) 0f else FastOutSlowInEasing.transform(clock.timeMs % PULSE_MS / PULSE_MS.toFloat())
        }
    }
}

/** A dot with a ring that pulses outward: "this is live". Decorative (hidden from TalkBack); static under reduced motion. */
@Composable
fun PulseDot(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 8.dp,
) {
    val beat = rememberHeartbeat()
    Box(
        modifier
            .size(size * 3)
            .drawBehind {
                val ring = beat.value
                if (ring > 0f) {
                    drawCircle(color.copy(alpha = (1f - ring) * 0.45f), radius = this.size.minDimension / 2f * (0.35f + 0.65f * ring))
                }
            }.clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

private const val PULSE_MS = 1400
