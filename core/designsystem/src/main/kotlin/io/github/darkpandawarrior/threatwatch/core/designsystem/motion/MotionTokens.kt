package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable

/**
 * Material 3 motion tokens held as plain numbers, for code that has no composition to read
 * `MaterialTheme.motionScheme` from (non-composable helpers, tests). Durations are the M3 spec values; the springs
 * are the M3 **Expressive** scheme (bouncier than standard) so hand-rolled primitives feel like the Material
 * components around them.
 * Spec: https://m3.material.io/styles/motion/easing-and-duration/tokens-specs
 */
object MotionTokens {
    /** M3 duration tokens in milliseconds (`md.sys.motion.duration.*`), those the app uses. */
    object Duration {
        const val SHORT3 = 150
        const val MEDIUM2 = 300
    }

    /** M3 expressive-scheme spring parameters (damping ratio, stiffness). Spatial = movement and size, effects = alpha and colour. */
    object Spring {
        const val SPATIAL_DEFAULT_DAMPING = 0.8f
        const val SPATIAL_DEFAULT_STIFFNESS = 380f
        const val SPATIAL_FAST_DAMPING = 0.6f
        const val SPATIAL_FAST_STIFFNESS = 800f
        const val EFFECTS_DEFAULT_DAMPING = 1f
        const val EFFECTS_DEFAULT_STIFFNESS = 1600f
    }
}

/** M3 spatial spring (movement, size); [snap] under reduced motion. Defaults to the default preset. */
fun <T> motionSpatialSpring(
    reducedMotion: Boolean,
    dampingRatio: Float = MotionTokens.Spring.SPATIAL_DEFAULT_DAMPING,
    stiffness: Float = MotionTokens.Spring.SPATIAL_DEFAULT_STIFFNESS,
): FiniteAnimationSpec<T> = if (reducedMotion) snap() else spring(dampingRatio, stiffness)

/** M3 effects spring (colour, alpha); [snap] under reduced motion. Critically damped. */
fun <T> motionEffectsSpring(
    reducedMotion: Boolean,
    dampingRatio: Float = MotionTokens.Spring.EFFECTS_DEFAULT_DAMPING,
    stiffness: Float = MotionTokens.Spring.EFFECTS_DEFAULT_STIFFNESS,
): FiniteAnimationSpec<T> = if (reducedMotion) snap() else spring(dampingRatio, stiffness)

/** [motionSpatialSpring] that follows [LocalReducedMotion]. */
@Composable
fun <T> motionSpatialSpring(
    dampingRatio: Float = MotionTokens.Spring.SPATIAL_DEFAULT_DAMPING,
    stiffness: Float = MotionTokens.Spring.SPATIAL_DEFAULT_STIFFNESS,
): FiniteAnimationSpec<T> = motionSpatialSpring(LocalReducedMotion.current, dampingRatio, stiffness)

/** [motionEffectsSpring] that follows [LocalReducedMotion]. */
@Composable
fun <T> motionEffectsSpring(
    dampingRatio: Float = MotionTokens.Spring.EFFECTS_DEFAULT_DAMPING,
    stiffness: Float = MotionTokens.Spring.EFFECTS_DEFAULT_STIFFNESS,
): FiniteAnimationSpec<T> = motionEffectsSpring(LocalReducedMotion.current, dampingRatio, stiffness)
