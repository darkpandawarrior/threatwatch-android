package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MotionClock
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

    /** The visible design space in design units: the stage's own size for a [FILL_DP] stage, else the declared design size. */
    var width: Float = 0f
        internal set
    var height: Float = 0f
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

/** How much of a screen a scene takes: at most one [Full] and one [Mini] per screen (the Sentinels placement rule). */
enum class SketchKind(
    val tag: String,
) {
    Full("sketch:full"),
    Mini("sketch:mini"),

    /** A pencil flourish (an underline) that is not a scene: it sits outside the one-full-one-mini budget. */
    Ornament("sketch:ornament"),
}

/** Pass as `designWidth` and `designHeight` to draw in dp units over the whole stage, with no letterboxing. */
const val FILL_DP = -1f

/** Pen width in design units for a stage drawn at scale [s], clamped so a tiny first measure never draws black blobs. */
internal fun penWidthUnits(
    strokeDp: Float,
    strokeScale: Float,
    density: Float,
    s: Float,
): Float = (strokeDp * strokeScale * density / s.coerceAtLeast(MIN_STAGE_SCALE)).coerceAtMost(MAX_PEN_UNITS)

private const val MIN_STAGE_SCALE = 0.2f
private const val MAX_PEN_UNITS = 9f

/**
 * The shared host for every scene: ONE frame clock, one pen, a design-space canvas scaled to fit. The
 * [content] block runs in the draw phase only; the clock's time and boil are read there, so a running
 * scene never recomposes. Under reduced motion nothing ticks and the scene draws at [staticAtMs].
 * [description] is the single TalkBack label; without one the scene is hidden from accessibility.
 * The visible window of the design space starts at ([designLeft], [designTop]) and is [designWidth] x
 * [designHeight]; a compact scene is the same drawing cropped to its figure and one prop.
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
    designLeft: Float = 0f,
    designTop: Float = 0f,
    kind: SketchKind = SketchKind.Full,
    motion: MotionClock? = null,
    restMs: Long = Long.MAX_VALUE,
    content: DrawScope.(SceneFrame) -> Unit,
) {
    val style = LocalSketchStyle.current
    val palette = rememberSketchPalette()
    // Scrolled away but still composed (a plain scroll container keeps its children): nothing to animate.
    var onScreen by remember { mutableStateOf(true) }
    // A scene on the screen's motion clock has no clock of its own and does not come to rest after a while.
    val clock = rememberSketchClock(playing && onScreen && motion == null, style.boil)
    // How long this scene has played on the motion clock. It stops changing, and so redrawing, once it rests.
    val played =
        remember(motion, restMs) {
            val since = Snapshot.withoutReadObservation { motion?.playMs ?: 0L }
            derivedStateOf { ((motion?.playMs ?: 0L) - since).coerceAtMost(restMs) }
        }
    val pen = remember { RoughPen() }
    val frame = remember { SceneFrame() }
    val a11y =
        if (description != null) {
            Modifier.semantics { contentDescription = description }
        } else {
            Modifier.clearAndSetSemantics { }
        }
    Canvas(modifier.onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }.clipToBounds().testTag(kind.tag).then(a11y)) {
        // A stage measured at zero size (first frame of an expanding or transitioning parent) has nothing to draw.
        if (size.minDimension <= 0f) return@Canvas
        val fill = designWidth == FILL_DP
        val s = if (fill) density else min(size.width / designWidth, size.height / designHeight)
        val ox = if (fill) 0f else (size.width - designWidth * s) / 2f
        val oy = if (fill) 0f else (size.height - designHeight * s) / 2f
        frame.width = if (fill) size.width / s else designWidth
        frame.height = if (fill) size.height / s else designHeight
        pen.color = palette.ink
        pen.roughness = style.roughness
        pen.strokeWidth = penWidthUnits(style.strokeDp, strokeScale, density, s)
        pen.hachureGap = 5f
        val still = motion?.still ?: clock.reduced
        val playMs = if (motion != null) played.value else clock.timeMs
        val boil = if (motion != null) (playMs * BOIL_FPS / 1_000L % BOIL_VARIANTS).toInt() else clock.boil
        pen.variant = if (style.boil) boil else 0
        frame.pen = pen
        frame.palette = palette
        frame.reduced = still
        frame.timeMs = if (still) staticAtMs else playMs
        translate(ox, oy) {
            scale(s, Offset.Zero) { translate(-designLeft, -designTop) { content(frame) } }
        }
    }
}
