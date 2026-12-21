package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/** Default TalkBack labels. Callers should pass a localised string; these keep a bare call accessible. */
object SceneText {
    const val Patrol = "A security guard patrols and checks a padlock"
    const val Detective = "A detective searches the ground with a magnifying glass and finds nothing"
    const val GuardAsleep = "A security guard dozes on a stool"
    const val GuardWakes = "A security guard wakes up, jumps to his feet and stretches"
    const val ShieldDeflect = "A figure shelters behind a shield while arrows bounce off"
    const val OfflineUmbrella = "A figure shelters under an umbrella from a rain of broken messages"
    const val WireFixer = "A figure repairs a sparking cable"
    const val AlarmBell = "A figure rings an alarm bell"
    const val AllClear = "A figure waves beside a radar screen showing nothing"
    const val SweepToBin = "A figure sweeps a card into a bin, then fishes it back out"
    const val ChaosMonkey = "A mischievous gremlin snips a cable"
    const val ShushCamera = "A figure shushes and covers a security camera"
    const val BugHunt = "A figure chases a scuttling bug with a net"
    const val ShieldDrawOn = "A shield sketches itself and a check mark appears"
    const val OnboardWatch = "A sentinel scans the horizon from a watch tower"
    const val OnboardSubscribe = "A figure pins notes to a board while a clock ticks"
    const val OnboardNotify = "A paper plane flies into a figure's hands"
}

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
