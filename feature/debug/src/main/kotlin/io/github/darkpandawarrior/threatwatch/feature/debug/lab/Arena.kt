package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Expression
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.FigureJoints
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Hat
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Poses
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.RoughPen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SketchStage
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawArrow
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawGremlin
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawGround
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawPadlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawShield
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawStickFigure
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.roughLine
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.roughRect
import kotlin.math.PI
import kotlin.math.sin

/** One arrow in the air. [start] is set by the first frame that sees it. */
private class Flight(
    val landed: Boolean,
    val delayMs: Long,
    val lane: Int,
    var start: Long = -1,
) {
    fun progress(now: Long): Float = if (start < 0) 0f else ((now - start - delayMs).toFloat() / FLIGHT_MS).coerceIn(0f, 1f)
}

/**
 * The wall. The gremlin shoots from outside; an arrow flies only when a shot has really been judged, and bounces
 * or gets over as that shot did. What has bounced lies at the foot of the wall and what got over sticks behind it,
 * so the picture still says it at rest and under reduced motion. It says nothing a screen reader needs that
 * [description] does not.
 */
@Composable
internal fun Arena(
    bounced: Int,
    landed: Int,
    waiting: Int,
    running: Boolean,
    lost: Boolean,
    allHeld: Boolean,
    description: String,
    modifier: Modifier = Modifier,
) {
    val still = LocalReducedMotion.current
    val flights = remember { mutableStateListOf<Flight>() }
    var now by remember { mutableLongStateOf(0L) }
    // What is already counted when the page opens does not fly again.
    var seenBounced by remember { mutableIntStateOf(bounced) }
    var seenLanded by remember { mutableIntStateOf(landed) }

    LaunchedEffect(bounced, landed) {
        val newBounced = (bounced - seenBounced).coerceAtLeast(0)
        val newLanded = (landed - seenLanded).coerceAtLeast(0)
        seenBounced = bounced
        seenLanded = landed
        if (still) return@LaunchedEffect
        // Landed ones are added first: with more shots than room in the air, the ones that matter are seen.
        val new = List(minOf(newLanded, IN_THE_AIR)) { true } + List(minOf(newBounced, IN_THE_AIR)) { false }
        new.take((IN_THE_AIR - flights.size).coerceAtLeast(0)).forEachIndexed { i, hit -> flights += Flight(hit, i * STAGGER_MS, i % LANES) }
    }
    val flying = flights.isNotEmpty()
    LaunchedEffect(flying) {
        while (flights.isNotEmpty()) {
            withFrameMillis { frame ->
                flights.forEach { if (it.start < 0) it.start = frame }
                now = frame
                flights.removeAll { it.progress(frame) >= 1f }
            }
        }
    }

    val joints = remember { FigureJoints() }
    SketchStage(
        modifier.fillMaxWidth().height(150.dp),
        designWidth = 360f,
        designHeight = 150f,
        description = description,
        playing = running || flying,
    ) { f ->
        val p = f.palette
        val pen = f.pen
        drawGround(pen, GROUND, 6f, 354f)
        drawWall(pen, p.ink)

        val hop = if (lost && flying) 6f * sin(f.timeMs / 90f) else 0f
        drawGremlin(pen, 34f, GROUND - hop.coerceAtLeast(0f), 66f, if (flying) 0.5f + 0.5f * sin(f.timeMs / 70f) else 0.2f, true, p.danger)

        val expression =
            when {
                lost -> Expression.Worried
                running -> Expression.Alert
                allHeld -> Expression.Happy
                else -> Expression.Neutral
            }
        drawStickFigure(pen, if (flying) Poses.Brace else Poses.Idle, joints, 232f, WALL_TOP, 62f, false, expression, Hat.Cap, f.blink())
        drawShield(pen, joints.frontHandX - 14f, joints.frontHandY + 2f, 24f, p.info, tickColor = p.success, tick = if (allHeld) 1f else 0f)
        drawPadlock(pen, 318f, GROUND - 22f, 34f, if (lost) 1f else 0f, if (lost) p.danger else p.success)

        // What lies still: placed by its number, so the same counts draw the same picture.
        repeat((bounced - flights.count { !it.landed }).coerceIn(0, PILE)) { i ->
            val x = 82f + (i * 37) % 104
            val tilt = ((i * 13) % 7 - 3).toFloat()
            drawArrow(pen, Offset(x, GROUND - 3f - (i % 3) * 3f + tilt), Offset(x + 16f, GROUND - 3f - (i % 3) * 3f), p.ink.copy(alpha = 0.55f), 4f)
        }
        // Either side of the padlock, so none hides behind it or behind the wall.
        repeat((landed - flights.count { it.landed }).coerceIn(0, PILE / 2)) { i ->
            val x = if (i % 2 == 0) 268f + (i * 13) % 26 else 340f + (i * 7) % 12
            drawArrow(pen, Offset(x - 12f, GROUND - 30f - (i % 4) * 3f), Offset(x, GROUND - 2f), p.danger, 7f)
        }
        // Thrown and not yet judged: they hang outside the wall until the run says which way they fell.
        repeat(waiting.coerceAtMost(PILE)) { i ->
            val x = 72f + (i * 41) % 112
            val y = 34f + (i * 23) % 48 + (if (running) 2f * sin((f.timeMs + i * 90L) / 200f) else 0f)
            drawArrow(pen, Offset(x, y), Offset(x + 14f, y), p.warning, 4f)
        }

        flights.forEach { flight ->
            val t = flight.progress(now)
            if (flight.start >= 0 && now - flight.start >= flight.delayMs) {
                val here = flightAt(flight, t)
                val behind = flightAt(flight, (t - 0.05f).coerceAtLeast(0f))
                val dx = here.x - behind.x
                val dy = here.y - behind.y
                val length = kotlin.math.hypot(dx, dy).coerceAtLeast(0.001f)
                drawArrow(pen, Offset(here.x - dx / length * 18f, here.y - dy / length * 18f), here, if (flight.landed) p.danger else p.accent, 6f)
                if (!flight.landed && t in HIT..(HIT + 0.14f)) sparks(pen, Offset(FACE, 58f + flight.lane * 9f), p.warning)
            }
        }
    }
}

private fun flightAt(
    flight: Flight,
    t: Float,
): Offset {
    val from = Offset(58f, 90f)
    val rise = sin(PI.toFloat() * t)
    return if (flight.landed) {
        val to = Offset(304f + flight.lane * 8f, GROUND - 24f)
        Offset(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t - (90f - flight.lane * 4f) * rise)
    } else {
        val face = Offset(FACE, 58f + flight.lane * 9f)
        if (t <= HIT) {
            val u = t / HIT
            Offset(from.x + (face.x - from.x) * u, from.y + (face.y - from.y) * u - 22f * sin(PI.toFloat() * u))
        } else {
            val u = (t - HIT) / (1f - HIT)
            val to = Offset(FACE - 38f - flight.lane * 14f, GROUND - 4f)
            Offset(face.x + (to.x - face.x) * u, face.y + (to.y - face.y) * u * u - 18f * sin(PI.toFloat() * u))
        }
    }
}

private fun DrawScope.drawWall(
    pen: RoughPen,
    ink: Color,
) {
    roughRect(pen, Offset(FACE + 2f, WALL_TOP), Size(44f, GROUND - WALL_TOP), ink)
    var y = WALL_TOP + 12f
    var course = 0
    while (y < GROUND - 4f) {
        roughLine(pen, Offset(FACE + 2f, y), Offset(FACE + 46f, y), ink.copy(alpha = ink.alpha * 0.5f), pen.strokeWidth * 0.7f)
        val joint = FACE + if (course % 2 == 0) 17f else 31f
        roughLine(pen, Offset(joint, y - 12f), Offset(joint, y), ink.copy(alpha = ink.alpha * 0.5f), pen.strokeWidth * 0.7f)
        y += 12f
        course++
    }
}

private fun DrawScope.sparks(
    pen: RoughPen,
    at: Offset,
    color: Color,
) {
    for (i in -1..1) {
        roughLine(pen, Offset(at.x - 4f, at.y + i * 4f), Offset(at.x - 13f, at.y + i * 10f), color)
    }
}

private const val GROUND = 134f
private const val WALL_TOP = 74f

/** The wall's outer face, where a bounced arrow turns. */
private const val FACE = 204f
private const val HIT = 0.62f
private const val FLIGHT_MS = 700f
private const val STAGGER_MS = 45L
private const val IN_THE_AIR = 16
private const val LANES = 4
private const val PILE = 24
