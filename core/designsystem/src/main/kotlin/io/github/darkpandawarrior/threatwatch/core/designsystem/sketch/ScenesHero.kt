package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.DpOffset
import kotlin.math.sin

// ---- SentinelHero: the feed's masthead stage ----
//
// One guard walks the whole width with a lantern, stops to set it down and look through a spyglass, shades its eyes at
// the far edge, turns and walks back. A reaction (new stories, a pull to refresh) freezes the patrol, startles the guard,
// draws a "!" thought bubble on and points down at the list; the patrol then resumes exactly where it stopped.
// Design units are dp: the stage fills its box, so the guard is the same size on every screen and only the walk grows.

private const val HERO_LOOP = 15200L
private const val HERO_REACT_MS = 3000L
private const val GUARD_HEIGHT = 112f
private const val SIDE_MARGIN = 44f
private const val GROUND_GAP = 14f
private const val LANTERN = 34f
private const val PING_RADIUS = 46f
private const val HERO_STATIC_MS = 4400L
private const val BUBBLE_ROOM = 100f

/** One hand at the eyepiece, the other steadying the tube, head tipped up at the horizon. */
private val SPY = pose(lean = 2f, head = -6f, frontArm = 150f, frontForearm = -42f, backArm = 122f, backForearm = -28f, frontThigh = 5f, backThigh = -6f)
private val POINT_DOWN = pose(lean = 6f, head = 2f, frontArm = 62f, frontForearm = 2f, backArm = 6f)
private val LEAN_BACK = pose(lean = -5f, head = -6f, frontArm = -10f, backArm = 12f)

private val heroPose =
    poseTrack(HERO_LOOP) {
        clip(0, 2600, Poses.Walk)
        at(2950, Poses.Idle)
        at(3400, SPY)
        at(5700, SPY)
        at(6100, Poses.Idle)
        clip(6300, 2700, Poses.Walk)
        at(9300, Poses.Idle)
        at(9500, Poses.Shade)
        at(10150, Poses.Shade)
        at(10300, Poses.Idle)
        clip(10400, 4600, Poses.Walk)
        at(15200, Poses.Idle)
    }

/** Where along the walkable span the guard is, 0..1. */
private val heroAlong =
    floatTrack(HERO_LOOP) {
        at(0, 0f)
        at(2600, 0.46f, Ease.Linear)
        at(6300, 0.46f, Ease.Linear)
        at(9000, 1f, Ease.Linear)
        at(10400, 1f, Ease.Linear)
        at(15000, 0f, Ease.Linear)
        at(15200, 0f, Ease.Linear)
    }

private val heroFace =
    floatTrack(HERO_LOOP) {
        at(0, 1f)
        at(10200, -1f, Ease.Hold)
        at(15100, 1f, Ease.Hold)
        at(15200, 1f, Ease.Hold)
    }

private val heroReact =
    poseTrack(HERO_REACT_MS) {
        at(0, Poses.Idle)
        at(200, Poses.Startle)
        at(560, LEAN_BACK)
        at(950, POINT_DOWN)
        at(2450, POINT_DOWN)
        at(HERO_REACT_MS, Poses.Idle)
    }

/**
 * The patrol's own clock: the scene clock minus the time spent reacting, so the walk resumes from the spot it stopped
 * at instead of jumping ahead. Draw-phase only; a new [step] is taken every frame.
 */
internal class PatrolClock(
    var seen: Int,
    private val reactMs: Long,
) {
    private var active = false
    private var startMs = 0L
    private var pausedMs = 0L

    /** Set by the [step] that began a fresh reaction: the patrol time it froze at. -1 on every other step. */
    var frozenAtMs = -1L
        private set

    /**
     * Moves to [timeMs]. A changed [key] starts a reaction (a second one during a reaction just restarts it in place).
     * Returns the milliseconds into the running reaction, or -1 when the guard is on patrol.
     */
    fun step(
        timeMs: Long,
        key: Int,
        reduced: Boolean,
    ): Long {
        frozenAtMs = -1L
        if (!reduced && key != seen) {
            seen = key
            if (active) pausedMs += timeMs - startMs else frozenAtMs = timeMs - pausedMs
            startMs = timeMs
            active = true
        }
        if (!active) return -1L
        val since = timeMs - startMs
        if (since < reactMs) return since
        pausedMs += reactMs
        active = false
        return -1L
    }

    /** The time the choreography is at: frozen while a reaction runs. */
    fun patrolMs(timeMs: Long): Long = if (active) startMs - pausedMs else timeMs - pausedMs
}

private class HeroHold {
    var x = 0f
    var right = true
}

private fun spanX(
    along: Float,
    width: Float,
): Float = SIDE_MARGIN + along * (width - 2f * SIDE_MARGIN).coerceAtLeast(0f)

/**
 * The feed masthead's stage, drawn behind the title: fill the hero box with it. [pingAt] is where the LIVE dot sits
 * in the stage (dp), and the pencil ping rings expand from it on the same [beat] the dot pulses on. Bump [reactKey]
 * and the guard reacts. Under reduced motion it holds one key pose (spyglass up, lantern on the ground) and nothing moves.
 */
@Composable
fun SentinelHero(
    beat: State<Float>,
    pingAt: DpOffset,
    modifier: Modifier = Modifier,
    reactKey: Int = 0,
    playing: Boolean = true,
) {
    val guard = remember { Actor() }
    val clock = remember { PatrolClock(reactKey, HERO_REACT_MS) }
    val hold = remember { HeroHold() }
    val key = rememberUpdatedState(reactKey)
    SketchStage(modifier, FILL_DP, FILL_DP, null, playing, staticAtMs = HERO_STATIC_MS, strokeScale = 1.5f) { f ->
        val p = f.palette
        val ground = f.height - GROUND_GAP
        drawGround(f.pen, ground, 8f, f.width - 8f)
        drawStars(f, ground)
        val ping = beat.value
        if (ping > 0f) drawPing(f.pen, pingAt.x.value, pingAt.y.value, PING_RADIUS, ping, p.accent.copy(alpha = 0.55f))

        // The patrol clock stands still while the guard reacts, so the walk resumes from the spot it stopped at.
        val since = clock.step(f.timeMs, key.value, f.reduced)
        if (clock.frozenAtMs >= 0L) {
            hold.x = spanX(heroAlong.sample(clock.frozenAtMs), f.width)
            hold.right = heroFace.sample(clock.frozenAtMs) > 0f
        }
        val reacting = since >= 0L
        val t = clock.patrolMs(f.timeMs)
        val x = if (reacting) hold.x else spanX(heroAlong.sample(t), f.width)
        val right = if (reacting) hold.right else heroFace.sample(t) > 0f
        val sgn = if (right) 1f else -1f

        val spying = !reacting && t.mod(HERO_LOOP) in 3300L..5800L
        if (reacting) heroReact.sampleInto(since, guard.anim.target) else heroPose.sampleInto(t, guard.anim.target)
        guard.anim.update(f.timeMs, f.reduced)
        val expression = if (reacting || spying) Expression.Alert else Expression.Neutral
        drawStickFigure(f.pen, guard.anim.current, guard.joints, x, ground, GUARD_HEIGHT, right, expression, Hat.Cap, f.blink(), f.pen.color)
        val j = guard.joints

        // The lantern: in the back hand, or stood on the ground beside the guard while the spyglass is up.
        val loopT = t.mod(HERO_LOOP)
        val down = if (reacting) 0f else between(loopT, 2950L, 3400L) - between(loopT, 5700L, 6200L)
        val flicker = if (f.reduced) 0.5f else 0.5f + 0.5f * sin(f.timeMs * 0.018f + 2f * sin(f.timeMs * 0.007f))
        val handX = j.backHandX
        val handY = j.backHandY + LANTERN * 0.52f
        val restX = x - sgn * 36f
        val restY = ground - LANTERN * 0.34f
        drawLantern(f.pen, lerp(handX, restX, down), lerp(handY, restY, down), LANTERN, flicker, p.warning)

        if (spying) {
            val sweep = -14f + 9f * sin(t * 0.0022f)
            val angle = if (right) sweep else 180f - sweep
            val glint = (0.5f + 0.5f * sin(t * 0.009f)).coerceIn(0f, 1f)
            drawSpyglass(f.pen, j.headX + sgn * j.headRadius * 0.7f, j.headY + j.headRadius * 0.1f, 46f, angle, glint, p.info)
        }
        if (reacting) drawReaction(f, j, since, x, ground, sgn)
    }
}

/** The "!" thought bubble and the two chevrons pointing down at the list. */
private fun DrawScope.drawReaction(
    f: SceneFrame,
    j: FigureJoints,
    since: Long,
    x: Float,
    ground: Float,
    sgn: Float,
) {
    val p = f.palette
    val fade = 1f - between(since, 2600L, HERO_REACT_MS)
    val on = drawOnFraction(since, 250L, 450L)
    // The title sits at the left of the stage, so the bubble goes to whichever side of the head is clear of it.
    val side = if (x < f.width - BUBBLE_ROOM) 1f else -1f
    val bx = j.headX + side * 44f
    val by = j.headY - 50f
    if (on > 0f) {
        roughCircle(f.pen, Offset(j.headX + side * 14f, j.headY - 24f), 3f, p.warning.copy(alpha = fade))
        roughCircle(f.pen, Offset(j.headX + side * 24f, j.headY - 34f), 4.5f, p.warning.copy(alpha = fade))
        roughPathOn(f.pen, Shapes.Cloud, on, Offset(bx, by), 1.05f, p.warning.copy(alpha = fade), f.pen.strokeWidth * 1.3f)
    }
    val pop = between(since, 650L, 900L)
    if (pop > 0f) drawExclaim(f.pen, bx, by + 5f, 24f * pop, p.warning.copy(alpha = fade))
    val arrows = drawOnFraction(since, 900L, 400L) * fade
    if (arrows > 0f) {
        val bob = 4f * sin(since * 0.012f)
        val ax = x + sgn * 62f
        for (i in 0..1) {
            val y = ground - 58f + i * 18f + bob
            val c = p.accent.copy(alpha = arrows * (1f - i * 0.35f))
            roughLine(f.pen, Offset(ax - 9f, y), Offset(ax, y + 8f), c, f.pen.strokeWidth * 1.4f)
            roughLine(f.pen, Offset(ax, y + 8f), Offset(ax + 9f, y), c, f.pen.strokeWidth * 1.4f)
        }
    }
}

/** A few pencil stars in the sky to the right of the title, each twinkling on its own rhythm. */
private fun DrawScope.drawStars(
    f: SceneFrame,
    ground: Float,
) {
    val w = f.width
    for (i in STARS.indices step 3) {
        val phase = STARS[i + 2]
        val a = if (f.reduced) 0.5f else 0.25f + 0.55f * (0.5f + 0.5f * sin(f.timeMs * 0.0031f + phase))
        val c = f.palette.ink.copy(alpha = a)
        val cx = w * STARS[i]
        val cy = ground * STARS[i + 1]
        roughLine(f.pen, Offset(cx - 4f, cy), Offset(cx + 4f, cy), c, f.pen.strokeWidth * 0.8f)
        roughLine(f.pen, Offset(cx, cy - 4f), Offset(cx, cy + 4f), c, f.pen.strokeWidth * 0.8f)
    }
}

/** x as a share of the width, y as a share of the ground height, a phase. */
private val STARS = floatArrayOf(0.60f, 0.52f, 0.4f, 0.78f, 0.62f, 2.1f, 0.90f, 0.46f, 4.3f)
