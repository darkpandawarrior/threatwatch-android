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
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.pose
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
        designWidth = STAGE_WIDTH,
        designHeight = STAGE_HEIGHT,
        description = description,
        playing = running || flying,
    ) { f ->
        val p = f.palette
        val pen = f.pen
        drawGround(pen, GROUND, 6f, 354f)
        drawWall(pen, p.ink)

        val hop = if (lost && flying) 6f * sin(f.timeMs / 90f) else 0f
        val gremlinGround = GROUND - hop.coerceAtLeast(0f)
        // Its scissors are shut, where the bow's arrow lies over them.
        drawGremlin(pen, GREMLIN_X, gremlinGround, GREMLIN, SHUT, true, p.danger)
        drawBow(pen, bowAt(gremlinGround), p.ink, p.danger)

        val expression =
            when {
                lost -> Expression.Worried
                running -> Expression.Alert
                allHeld -> Expression.Happy
                else -> Expression.Neutral
            }
        // The guard of the feed's watch dial: the same figure, cap, height and line, with a shield for his lantern.
        val width = pen.strokeWidth
        val roughness = pen.roughness
        pen.strokeWidth = GUARD_STROKE.toPx() / fit()
        pen.roughness = GUARD_ROUGHNESS
        drawStickFigure(pen, if (flying) Bracing else Guarding, joints, GUARD_X, WALL_TOP, GUARD_HEIGHT, false, expression, Hat.Cap, f.blink())
        // Held by its near edge, so the arm that carries it is in the open.
        drawShield(pen, joints.frontHandX - SHIELD * 0.34f, joints.frontHandY + 2f, SHIELD, p.info, tickColor = p.success, tick = if (allHeld) 1f else 0f)
        drawPadlock(pen, 318f, GROUND - 22f, 34f, if (lost) 1f else 0f, if (lost) p.danger else p.success)

        pen.strokeWidth = ARROW_STROKE.toPx() / fit()
        pen.roughness = GUARD_ROUGHNESS
        // What lies still: placed by its number, so the same counts draw the same picture.
        repeat((bounced - flights.count { !it.landed }).coerceIn(0, PILE)) { i ->
            // Each stands in the ground where it fell back, clear of the next.
            val x = 78f + i * 14f
            val lean = LEANS[i % LEANS.size]
            drawArrow(pen, Offset(x + lean, GROUND - 20f - (i % 3) * 3f), Offset(x, GROUND - 1f), p.accent, HEAD - 2f)
        }
        // Either side of the padlock, so none hides behind it or behind the wall.
        repeat((landed - flights.count { it.landed }).coerceIn(0, LANDED_PILE)) { i ->
            val x = listOf(284f, 348f, 272f, 340f, 294f, 356f)[i]
            drawArrow(pen, Offset(x - 14f, GROUND - 30f), Offset(x, GROUND - 2f), p.danger, HEAD)
        }
        // Thrown and not yet judged: they hang outside the wall until the run ends.
        if (running) {
            repeat(waiting.coerceAtMost(HANGING)) { i ->
                val x = 74f + (i % 3) * 36f + (i / 3 % 2) * 14f
                val y = 30f + (i / 3) * 16f + 2f * sin((f.timeMs + i * 90L) / 200f)
                drawArrow(pen, Offset(x, y), Offset(x + ARROW, y), p.warning, HEAD)
            }
        }

        flights.forEach { flight ->
            val t = flight.progress(now)
            if (flight.start >= 0 && now - flight.start >= flight.delayMs) {
                val here = flightAt(flight, t)
                val behind = flightAt(flight, (t - 0.05f).coerceAtLeast(0f))
                val dx = here.x - behind.x
                val dy = here.y - behind.y
                val length = kotlin.math.hypot(dx, dy).coerceAtLeast(0.001f)
                drawArrow(pen, Offset(here.x - dx / length * ARROW, here.y - dy / length * ARROW), here, if (flight.landed) p.danger else p.accent, HEAD)
                if (!flight.landed && t in HIT..(HIT + 0.14f)) sparks(pen, Offset(FACE, hitHeight(flight.lane)), p.warning)
            }
        }
        pen.strokeWidth = width
        pen.roughness = roughness
    }
}

/** Design units to pixels, as [SketchStage] fits its design box. */
private fun DrawScope.fit(): Float = minOf(size.width / STAGE_WIDTH, size.height / STAGE_HEIGHT)

private fun bowAt(groundY: Float) = Offset(GREMLIN_X + 0.26f * GREMLIN, groundY - 0.52f * GREMLIN)

private fun hitHeight(lane: Int) = 66f + lane * 5f

private fun flightAt(
    flight: Flight,
    t: Float,
): Offset {
    val from = bowAt(GROUND)
    val rise = sin(PI.toFloat() * t)
    return if (flight.landed) {
        val to = Offset(280f + flight.lane * 9f, GROUND - 16f)
        Offset(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t - (96f - flight.lane * 4f) * rise)
    } else {
        val face = Offset(FACE, hitHeight(flight.lane))
        if (t <= HIT) {
            val u = t / HIT
            Offset(from.x + (face.x - from.x) * u, from.y + (face.y - from.y) * u - 18f * sin(PI.toFloat() * u))
        } else {
            val u = (t - HIT) / (1f - HIT)
            val to = Offset(FACE - 38f - flight.lane * 18f, GROUND - 4f)
            Offset(face.x + (to.x - face.x) * u, face.y + (to.y - face.y) * u * u - 18f * sin(PI.toFloat() * u))
        }
    }
}

private fun DrawScope.drawBow(
    pen: RoughPen,
    hand: Offset,
    ink: Color,
    arrow: Color,
) {
    val top = Offset(hand.x - 2f, hand.y - 19f)
    val bottom = Offset(hand.x - 2f, hand.y + 19f)
    val upper = Offset(hand.x + 8f, hand.y - 11f)
    val lower = Offset(hand.x + 8f, hand.y + 11f)
    val grip = Offset(hand.x + 10f, hand.y)
    listOf(top to upper, upper to grip, grip to lower, lower to bottom).forEach { (a, b) -> roughLine(pen, a, b, ink, pen.strokeWidth * 1.3f) }
    val nock = Offset(hand.x - 9f, hand.y)
    roughLine(pen, top, nock, ink.copy(alpha = ink.alpha * 0.6f), pen.strokeWidth * 0.6f)
    roughLine(pen, nock, bottom, ink.copy(alpha = ink.alpha * 0.6f), pen.strokeWidth * 0.6f)
    drawArrow(pen, nock, Offset(hand.x + 24f, hand.y), arrow, 8f)
}

private fun DrawScope.drawWall(
    pen: RoughPen,
    ink: Color,
) {
    roughRect(pen, Offset(WALL_LEFT, WALL_TOP), Size(WALL_WIDTH, GROUND - WALL_TOP), ink)
    var y = WALL_TOP + 12f
    var course = 0
    while (y < GROUND - 4f) {
        roughLine(pen, Offset(WALL_LEFT, y), Offset(WALL_LEFT + WALL_WIDTH, y), ink.copy(alpha = ink.alpha * 0.5f), pen.strokeWidth * 0.7f)
        val joint = WALL_LEFT + if (course % 2 == 0) 19f else 37f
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

private const val STAGE_WIDTH = 360f
private const val STAGE_HEIGHT = 150f
private const val GROUND = 134f
private const val WALL_TOP = 88f
private const val WALL_LEFT = 196f
private const val WALL_WIDTH = 56f
private const val GUARD_X = 224f

/** As on the watch dial: 45 dp tall, drawn with a 2 dp line. */
private const val GUARD_HEIGHT = 45f
private val GUARD_STROKE = 2.dp
private const val GUARD_ROUGHNESS = 0.4f
private const val SHIELD = 18f
private const val GREMLIN_X = 34f

/** The scissors in its hand, at no angle. */
private const val SHUT = -10f / 26f
private const val GREMLIN = 66f
private val ARROW_STROKE = 2.dp
private const val ARROW = 26f
private const val HEAD = 9f

/** Where a bounced arrow turns: the face of the shield. */
private const val FACE = 200f

/** Feet apart and the shield arm out: arms and legs all read, at the size the dial draws him. */
private val Guarding = pose(lean = 2f, backArm = -64f, backForearm = 56f, frontArm = 84f, frontForearm = 8f, backThigh = -32f, backKnee = 2f, frontThigh = 34f, frontKnee = 20f)
private val Bracing = pose(lean = 12f, head = 6f, backArm = -70f, backForearm = 60f, frontArm = 88f, frontForearm = 6f, backThigh = -36f, backKnee = 12f, frontThigh = 40f, frontKnee = 34f)

private const val HIT = 0.62f
private const val FLIGHT_MS = 700f
private const val STAGGER_MS = 45L
private const val IN_THE_AIR = 16
private const val LANES = 4
private val LEANS = floatArrayOf(14f, 9f, 17f, 11f)
private const val PILE = 8
private const val LANDED_PILE = 6
private const val HANGING = 12
