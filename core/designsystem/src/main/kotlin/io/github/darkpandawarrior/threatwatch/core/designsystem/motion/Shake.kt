package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity

/**
 * A short horizontal head-shake each time [trigger] increases ("no, that did not work"). The first value (0) never
 * shakes, so a screen that reads a counter from its state does not shake on open. A no-op under reduced motion:
 * pair it with a snackbar and a haptic, which carry the message without movement.
 */
@Composable
fun Modifier.shake(trigger: Int): Modifier {
    if (LocalReducedMotion.current) return this
    val offset = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            offset.animateTo(
                0f,
                keyframes {
                    durationMillis = SHAKE_MS
                    -SHAKE_DP at SHAKE_MS / 7
                    SHAKE_DP at SHAKE_MS * 2 / 7
                    -SHAKE_DP * 0.7f at SHAKE_MS * 3 / 7
                    SHAKE_DP * 0.5f at SHAKE_MS * 4 / 7
                    -SHAKE_DP * 0.25f at SHAKE_MS * 5 / 7
                    0f at SHAKE_MS
                },
            )
        }
    }
    val px = LocalDensity.current.density
    return graphicsLayer { translationX = offset.value * px }
}

private const val SHAKE_MS = 420
private const val SHAKE_DP = 12f
