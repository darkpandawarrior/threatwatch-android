package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier

/**
 * The two scopes a shared-element transition needs: the root `SharedTransitionLayout`'s and the
 * destination's own `AnimatedVisibilityScope`. Passed as one nullable parameter (not a CompositionLocal)
 * so a screen shown outside a NavHost, such as a preview or a test, simply gets `null` and no sharing.
 */
@Stable
class SharedScopes(
    val transition: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
)

/**
 * Marks this node as one end of a shared bounds transition. Null-safe: with no [scopes], or under reduced
 * motion, it is a no-op. Adapted from the Mileway app's `WhatsNewSharedBounds`.
 */
@Composable
fun Modifier.storySharedBounds(
    key: String,
    scopes: SharedScopes?,
): Modifier {
    if (scopes == null || LocalReducedMotion.current) return this
    return with(scopes.transition) {
        sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = scopes.visibility,
        )
    }
}

/** Shared keys: the same story shares its title and its section chip between the card and the detail. */
fun storyTitleKey(activityKey: String) = "story_${activityKey}_title"

fun storySectionKey(activityKey: String) = "story_${activityKey}_section"
