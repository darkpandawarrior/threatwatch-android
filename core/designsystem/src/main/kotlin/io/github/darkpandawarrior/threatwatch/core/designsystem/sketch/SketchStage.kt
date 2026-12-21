package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LocalSemanticColors
import kotlin.math.min

/**
 * Pencil colours for a scene: [ink] is the theme's onSurface at about 85% (graphite on light, chalk on
 * dark) and the coloured pencils come from the semantic palette, so every scene follows both themes.
 */
@Immutable
class SketchPalette(
    val ink: Color,
    val accent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
)

@Composable
fun rememberSketchPalette(): SketchPalette {
    val cs = MaterialTheme.colorScheme
    val sem = LocalSemanticColors.current
    return remember(cs, sem) {
        SketchPalette(
            ink = cs.onSurface.copy(alpha = 0.85f),
            accent = cs.primary,
            danger = sem.danger,
            success = sem.success,
            warning = sem.warning,
            info = sem.info,
        )
    }
}

/** Look knobs, provided once (the gallery lets you play with them). */
@Immutable
data class SketchStyle(
    val roughness: Float = 1f,
    val boil: Boolean = true,
    val strokeDp: Float = 1.7f,
)

val LocalSketchStyle = compositionLocalOf { SketchStyle() }

/** What a scene's draw block sees each frame. One instance per stage, mutated in place. */
class SceneFrame internal constructor() {
    lateinit var pen: RoughPen
        internal set
    lateinit var palette: SketchPalette
        internal set

    /** Choreography time: the shared clock, or the scene's static key time under reduced motion. */
    var timeMs: Long = 0L
        internal set
    var reduced: Boolean = false
        internal set

    fun blink(offsetMs: Long = 0L): Boolean = !reduced && blinkClosed(timeMs, offsetMs)
}

/** A figure with its own spring-animated pose and joint buffer. */
class Actor {
    val anim = PoseAnimator()
    val joints = FigureJoints()
}

/** Samples [track] at the frame time, springs the actor toward it, and draws the figure. */
fun DrawScope.drawActor(
    f: SceneFrame,
    actor: Actor,
    track: PoseTrack,
    x: Float,
    groundY: Float,
    h: Float,
    faceRight: Boolean = true,
    expression: Expression = Expression.Neutral,
    hat: Hat = Hat.None,
    blinkOffsetMs: Long = 0L,
    color: Color = f.pen.color,
) {
    track.sampleInto(f.timeMs, actor.anim.target)
    actor.anim.update(f.timeMs, f.reduced)
    drawStickFigure(f.pen, actor.anim.current, actor.joints, x, groundY, h, faceRight, expression, hat, f.blink(blinkOffsetMs), color)
}

/**
 * The shared host for every scene: ONE frame clock, one pen, a design-space canvas scaled to fit. The
 * [content] block runs in the draw phase only; the clock's time and boil are read there, so a running
 * scene never recomposes. Under reduced motion nothing ticks and the scene draws at [staticAtMs].
 * [description] is the single TalkBack label; without one the scene is hidden from accessibility.
 */
@Composable
fun SketchStage(
    modifier: Modifier,
    designWidth: Float,
    designHeight: Float,
    description: String?,
    playing: Boolean = true,
    staticAtMs: Long = 0L,
    strokeScale: Float = 1f,
    content: DrawScope.(SceneFrame) -> Unit,
) {
    val style = LocalSketchStyle.current
    val palette = rememberSketchPalette()
    val clock = rememberSketchClock(playing, style.boil)
    val pen = remember { RoughPen() }
    val frame = remember { SceneFrame() }
    val a11y =
        if (description != null) {
            Modifier.semantics { contentDescription = description }
        } else {
            Modifier.clearAndSetSemantics { }
        }
    Canvas(modifier.clipToBounds().then(a11y)) {
        val s = min(size.width / designWidth, size.height / designHeight)
        val ox = (size.width - designWidth * s) / 2f
        val oy = (size.height - designHeight * s) / 2f
        pen.color = palette.ink
        pen.roughness = style.roughness
        pen.strokeWidth = style.strokeDp * strokeScale * density / s
        pen.hachureGap = 5f
        pen.variant = if (style.boil) clock.boil else 0
        frame.pen = pen
        frame.palette = palette
        frame.reduced = clock.reduced
        frame.timeMs = if (clock.reduced) staticAtMs else clock.timeMs
        translate(ox, oy) {
            scale(s, Offset.Zero) { content(frame) }
        }
    }
}
