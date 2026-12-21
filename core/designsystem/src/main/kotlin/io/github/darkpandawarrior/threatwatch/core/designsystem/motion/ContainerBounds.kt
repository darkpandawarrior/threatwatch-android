package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Generic sibling of [storySharedBounds] for a container that morphs into another screen (the list's FAB into the
 * editor): both ends carry the same [key] and the bounds grow from one to the other, clipped to [shape] while in
 * flight. Null-safe and a no-op under reduced motion, like its sibling.
 */
@Composable
fun Modifier.containerBounds(
    key: String,
    scopes: SharedScopes?,
    shape: Shape = RoundedCornerShape(CONTAINER_CORNER_DP.dp),
): Modifier {
    if (scopes == null || LocalReducedMotion.current) return this
    return with(scopes.transition) {
        sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = scopes.visibility,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

private const val CONTAINER_CORNER_DP = 28
