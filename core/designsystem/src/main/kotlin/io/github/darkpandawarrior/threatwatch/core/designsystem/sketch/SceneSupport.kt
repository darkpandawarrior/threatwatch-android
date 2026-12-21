package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

internal fun lerp(
    a: Float,
    b: Float,
    f: Float,
): Float = a + (b - a) * f

/** 0..1..0 half-sine over [startMs, endMs] of the looped time [t]; 0 outside. */
internal fun bump(
    t: Long,
    startMs: Long,
    endMs: Long,
): Float {
    if (t < startMs || t > endMs) return 0f
    return sin(PI.toFloat() * (t - startMs) / (endMs - startMs))
}

/** Position within a repeating [periodMs], 0..1. */
internal fun phase(
    t: Long,
    periodMs: Long,
): Float = (t % periodMs).toFloat() / periodMs

/** Linear 0..1 progress of [t] between [startMs] and [endMs]. */
internal fun between(
    t: Long,
    startMs: Long,
    endMs: Long,
): Float = ((t - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)

/** Draws a "!" above [x],[y]. */
internal fun DrawScope.drawExclaim(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
) {
    roughLine(pen, Offset(x, y - size), Offset(x, y - size * 0.3f), color, pen.strokeWidth * 1.5f)
    drawCircle(color, pen.strokeWidth * 1.1f, Offset(x, y))
}

/** Draws a "?" centred on [x],[y]. */
internal fun DrawScope.drawQuestion(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
) {
    roughPath(pen, Shapes.Question, Offset(x, y), size / 24f, color, pen.strokeWidth * 1.3f)
    drawCircle(color, pen.strokeWidth * 1.1f, Offset(x, y + 9f * size / 24f))
}

/** A held magnifier: the handle's end sits in the hand, the lens trails below and ahead of it. */
internal fun DrawScope.drawHeldMagnifier(
    pen: RoughPen,
    handX: Float,
    handY: Float,
    size: Float,
    handleAngleDeg: Float,
    glint: Float,
    glass: Color,
) {
    val rad = handleAngleDeg * (PI / 180.0).toFloat()
    val reach = size * 0.8f
    // The handle points from the lens toward the hand, so the lens sits opposite that direction.
    val lx = handX - kotlin.math.cos(rad) * reach
    val ly = handY - sin(rad) * reach
    drawMagnifier(pen, lx, ly, size, handleAngleDeg, glint, glass = glass)
}

/** A window onto a scene's 360 x 160 design space: where it starts and how much of it shows. */
internal class Crop(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private const val MINI_HEIGHT_DP = 32f

/**
 * Hosts a scene either full width ([full], about one design unit per dp) or as the 32dp mini ([mini]): the same
 * drawing cropped to the figure and one prop, so the mini needs no second choreography.
 */
@Composable
internal fun SceneStage(
    modifier: Modifier,
    compact: Boolean,
    full: Crop,
    mini: Crop,
    description: String?,
    playing: Boolean,
    staticAtMs: Long,
    content: DrawScope.(SceneFrame) -> Unit,
) {
    if (compact) {
        SketchStage(
            modifier.height(MINI_HEIGHT_DP.dp).width((MINI_HEIGHT_DP * mini.width / mini.height).dp),
            mini.width, mini.height, description, playing, staticAtMs,
            strokeScale = 0.8f, designLeft = mini.left, designTop = mini.top, kind = SketchKind.Mini, content = content,
        )
    } else {
        SketchStage(
            modifier.fillMaxWidth().height(full.height.dp),
            full.width, full.height, description, playing, staticAtMs,
            designLeft = full.left, designTop = full.top, content = content,
        )
    }
}
