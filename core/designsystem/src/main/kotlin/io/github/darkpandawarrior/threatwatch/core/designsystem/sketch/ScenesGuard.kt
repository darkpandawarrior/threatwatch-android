package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import kotlin.math.PI
import kotlin.math.sin

// ---- SentinelPatrol ----

private const val PATROL_LOOP = 12000L
private const val GROUND = 130f
private const val REACT_MS = 1500L

private val patrolPose =
    poseTrack(PATROL_LOOP) {
        clip(0, 2600, Poses.Walk)
        at(3000, Poses.PeerLow)
        at(4500, Poses.PeerLow)
        at(4850, Poses.Idle)
        clip(5000, 2400, Poses.Walk)
        at(7600, Poses.LookLeft)
        at(7900, Poses.LookLeft)
        clip(8100, 3900, Poses.Walk)
    }
private val patrolX =
    floatTrack(PATROL_LOOP) {
        at(0, 30f)
        at(2600, 160f, Ease.Linear)
        at(5000, 160f, Ease.Linear)
        at(7400, 320f, Ease.Linear)
        at(8100, 320f, Ease.Linear)
        at(12000, 30f, Ease.Linear)
    }
private val patrolFace =
    floatTrack(PATROL_LOOP) {
        at(0, 1f)
        at(7700, -1f, Ease.Hold)
        at(12000, -1f, Ease.Hold)
    }

private const val TINY_LOOP = 6400L
private val tinyPose =
    poseTrack(TINY_LOOP) {
        clip(0, 2800, Poses.Walk)
        at(3000, Poses.LookLeft)
        at(3200, Poses.LookLeft)
        clip(3400, 3000, Poses.Walk)
    }
private val tinyX =
    floatTrack(TINY_LOOP) {
        at(0, 24f)
        at(2800, 176f, Ease.Linear)
        at(3400, 176f, Ease.Linear)
        at(6400, 24f, Ease.Linear)
    }
private val tinyFace =
    floatTrack(TINY_LOOP) {
        at(0, 1f)
        at(3100, -1f, Ease.Hold)
        at(6400, -1f, Ease.Hold)
    }

private val REACT_LOOK = pose(lean = -3f, head = -18f, frontArm = 138f, frontForearm = 8f, backArm = 6f)

/** Look-up-and-point when new stories arrive: held for [REACT_MS], then the patrol carries on. */
private val reactPose =
    poseTrack(REACT_MS) {
        at(0, Poses.Idle)
        at(260, REACT_LOOK)
        at(REACT_MS - 300, REACT_LOOK)
        at(REACT_MS, Poses.Idle)
    }

/** Bookkeeping for one patrol's reaction: the key last seen and the scene time it changed. Draw-phase only. */
private class Reaction {
    var seen = 0
    var startMs = -REACT_MS - 1
    var holdX = 0f
    var holdRight = true
}

/**
 * A guard walks a line, stops to check a padlock on a gate post, walks on, turns and comes back. [compact] is the 32dp
 * strip for the feed header. Bump [reactKey] and the guard stops, looks up and points for about a second and a half.
 */
@Composable
fun SentinelPatrol(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    reactKey: Int = 0,
    description: String? = stringResource(R.string.sketch_patrol),
) {
    val guard = remember { Actor() }
    val reaction = remember { Reaction().also { it.seen = reactKey } }
    val key = rememberUpdatedState(reactKey)
    // Returns the 0..1 progress of a running reaction, or -1 when the guard is on patrol.
    fun SceneFrame.reacting(
        x: Float,
        right: Boolean,
    ): Float {
        if (reduced) return -1f
        if (key.value != reaction.seen) {
            reaction.seen = key.value
            reaction.startMs = timeMs
            reaction.holdX = x
            reaction.holdRight = right
        }
        val since = timeMs - reaction.startMs
        return if (since in 0L..REACT_MS) since.toFloat() / REACT_MS else -1f
    }
    if (compact) {
        SketchStage(modifier.fillMaxWidth().height(32.dp), 200f, 48f, description, playing, staticAtMs = 800L, strokeScale = 1.1f, kind = SketchKind.Mini) { f ->
            drawGround(f.pen, 46f, 4f, 196f)
            val x = tinyX.sample(f.timeMs)
            val right = tinyFace.sample(f.timeMs) > 0f
            val r = f.reacting(x, right)
            if (r >= 0f) {
                drawReacting(f, guard, r, reaction, 46f, 40f, 0.5f)
            } else {
                drawActor(f, guard, tinyPose, x, 46f, 40f, right, Expression.Neutral, Hat.Cap)
            }
        }
        return
    }
    SketchStage(modifier.fillMaxWidth().height(106.dp), 360f, 106f, description, playing, staticAtMs = 3700L, designTop = 36f) { f ->
        val t = f.timeMs % PATROL_LOOP
        val p = f.palette
        drawGround(f.pen, GROUND, 6f, 354f)
        // The gate post with its padlock.
        roughLine(f.pen, Offset(208f, GROUND), Offset(208f, 84f), p.ink, f.pen.strokeWidth * 1.6f)
        roughLine(f.pen, Offset(208f, 92f), Offset(224f, 92f), p.ink)
        val rattle = bump(t, 3300L, 3900L)
        drawPadlock(f.pen, 208f, 100f, 26f, open = rattle * 0.5f + if (t in 3300L..3900L) 0.15f * sin((t - 3300L) * 0.05f) else 0f, tint = p.warning)
        val tick = drawOnFraction(t, 4000L, 450L) * (1f - between(t, 4700L, 5100L))
        if (tick > 0f) roughPathOn(f.pen, Shapes.Tick, tick, Offset(208f, 66f), 0.45f, p.success, f.pen.strokeWidth * 1.8f)
        val x = patrolX.sample(f.timeMs)
        val right = patrolFace.sample(f.timeMs) > 0f
        val r = f.reacting(x, right)
        if (r >= 0f) {
            drawReacting(f, guard, r, reaction, GROUND, 78f, 1f)
        } else {
            drawActor(f, guard, patrolPose, x, GROUND, 78f, right, if (t in 3000L..4500L) Expression.Alert else Expression.Neutral, Hat.Cap)
        }
    }
}

/** The look-up pose on the spot where the guard stopped, with a "!" popping over its head. */
private fun DrawScope.drawReacting(
    f: SceneFrame,
    guard: Actor,
    progress: Float,
    reaction: Reaction,
    groundY: Float,
    h: Float,
    unit: Float,
) {
    val since = (progress * REACT_MS).toLong()
    // Sample the reaction track on its own clock but spring on the scene clock, so the pose blends in and out.
    reactPose.sampleInto(since, guard.anim.target)
    guard.anim.update(f.timeMs, f.reduced)
    drawStickFigure(f.pen, guard.anim.current, guard.joints, reaction.holdX, groundY, h, reaction.holdRight, Expression.Alert, Hat.Cap, f.blink(), f.pen.color)
    val j = guard.joints
    val pop = bump(since, 120L, REACT_MS - 200L)
    if (pop > 0f) drawExclaim(f.pen, j.headX, j.headY - 22f * unit, 18f * unit * pop.coerceAtMost(1f), f.palette.warning)
}

// ---- DetectiveSearch ----

private const val DETECTIVE_LOOP = 9000L
private val detectivePose =
    poseTrack(DETECTIVE_LOOP) {
        clip(0, 1200, Poses.Walk)
        at(1400, Poses.PeerLow)
        at(1900, Poses.Peer)
        at(2400, Poses.PeerLow)
        at(2800, Poses.Peer)
        clip(2900, 900, Poses.Walk)
        at(4000, Poses.PeerLow)
        at(4500, Poses.Peer)
        at(5000, Poses.PeerLow)
        at(5400, Poses.Peer)
        clip(5500, 900, Poses.Walk)
        at(6600, Poses.PeerLow)
        at(7000, Poses.Peer)
        at(7300, Poses.PeerLow)
        at(7700, Poses.Shrug)
        at(8000, Poses.Shrug)
        clip(8100, 900, Poses.Run)
    }
private val detectiveX =
    floatTrack(DETECTIVE_LOOP) {
        at(0, 50f)
        at(1200, 100f, Ease.Linear)
        at(2900, 100f, Ease.Linear)
        at(3800, 170f, Ease.Linear)
        at(5500, 170f, Ease.Linear)
        at(6400, 230f, Ease.Linear)
        at(8000, 230f, Ease.Linear)
        at(9000, 50f, Ease.Linear)
    }
private val detectiveFace =
    floatTrack(DETECTIVE_LOOP) {
        at(0, 1f)
        at(8050, -1f, Ease.Hold)
        at(9000, -1f, Ease.Hold)
    }

/** A detective in a fedora sweeps a magnifier over the ground, finds nothing, shrugs and bolts: the empty-search scene. */
@Composable
fun DetectiveSearch(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_detective),
) {
    val sleuth = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(120.dp), 360f, 120f, description, playing, staticAtMs = 7800L, designTop = 22f) { f ->
        val t = f.timeMs % DETECTIVE_LOOP
        val p = f.palette
        drawGround(f.pen, GROUND, 6f, 354f)
        val x = detectiveX.sample(f.timeMs)
        val right = detectiveFace.sample(f.timeMs) > 0f
        val shrugging = t in 7600L..8050L
        drawActor(f, sleuth, detectivePose, x, GROUND, 78f, right, if (shrugging) Expression.Worried else Expression.Alert, Hat.Fedora)
        if (!shrugging && t < 8050L) {
            val j = sleuth.joints
            val glint = (0.5f + 0.5f * sin(t * 0.012f)).coerceIn(0f, 1f)
            drawHeldMagnifier(f.pen, j.frontHandX, j.frontHandY, 34f, if (right) -140f else -40f, glint, p.info)
        }
        if (shrugging) {
            val j = sleuth.joints
            drawQuestion(f.pen, j.headX - 14f, j.headY - 30f, 22f, p.warning)
            drawQuestion(f.pen, j.headX + 18f, j.headY - 38f, 16f, p.warning)
        }
    }
}

// ---- GuardAsleep / GuardWakes ----

private const val SEAT_H = 0.2f

private val sleepPose = poseTrack(2600) { clip(0, 2600, Poses.Sleep) }

/** A guard dozes on a stool beside an unattended padlock, snoring: a paused subscription. */
@Composable
fun GuardAsleep(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_guard_asleep),
) {
    val guard = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 30f, 360f, 112f), Crop(120f, 30f, 190f, 108f), description, playing, staticAtMs = 600L) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        drawStool(f.pen, 170f, GROUND - SEAT_H * 78f, 40f, GROUND)
        drawActor(f, guard, sleepPose, 170f, GROUND, 78f, true, Expression.Sleepy, Hat.Cap)
        val j = guard.joints
        drawZzz(f.pen, j.headX + 16f, j.headY - 8f, 22f, phase(t, 3200L), p.info)
        val bubble = 4f + 4f * (0.5f + 0.5f * sin(2f * PI.toFloat() * phase(t, 2600L)))
        roughCircle(f.pen, Offset(j.headX + 18f, j.headY + 4f), bubble, p.info.copy(alpha = 0.7f))
        roughLine(f.pen, Offset(270f, GROUND), Offset(270f, 96f), p.ink, f.pen.strokeWidth * 1.5f)
        drawPadlock(f.pen, 270f, 104f, 24f, open = 1f, tint = p.warning)
    }
}

private const val WAKES_LOOP = 6400L
private val wakesPose =
    poseTrack(WAKES_LOOP) {
        clip(0, 1700, Poses.Sleep)
        at(1900, Poses.Startle)
        at(2300, Poses.Startle)
        at(2700, Poses.Idle)
        at(3000, Poses.Stretch)
        at(3900, Poses.Stretch)
        clip(4200, 800, Poses.Wave)
        at(5200, Poses.Idle)
        at(5700, Poses.Sit)
        at(6100, Poses.SleepSit)
        at(6400, Poses.SleepSit)
    }
private val wakesX =
    floatTrack(WAKES_LOOP) {
        at(0, 170f)
        at(1800, 170f)
        at(2500, 140f)
        at(5200, 140f)
        at(5700, 170f)
        at(6400, 170f)
    }

/** The guard jumps off the stool, stretches, waves, and settles back down: a subscription resuming. */
@Composable
fun GuardWakes(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_guard_wakes),
) {
    val guard = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 28f, 360f, 114f), Crop(120f, 28f, 190f, 114f), description, playing, staticAtMs = 3500L) { f ->
        val p = f.palette
        val t = f.timeMs % WAKES_LOOP
        drawGround(f.pen, GROUND, 6f, 354f)
        drawStool(f.pen, 170f, GROUND - SEAT_H * 78f, 40f, GROUND)
        val sleeping = t < 1800L || t > 5700L
        val expr =
            when {
                sleeping -> Expression.Sleepy
                t < 2800L -> Expression.Alert
                else -> Expression.Happy
            }
        drawActor(f, guard, wakesPose, wakesX.sample(f.timeMs), GROUND, 78f, true, expr, Hat.Cap)
        val j = guard.joints
        if (sleeping) drawZzz(f.pen, j.headX + 16f, j.headY - 8f, 22f, phase(t, 3200L), p.info)
        if (t in 1900L..2500L) drawExclaim(f.pen, j.headX, j.headY - 22f, 18f, p.warning)
        if (t in 1900L..2400L) drawDust(f.pen, 170f, GROUND, 26f, between(t, 1900L, 2400L), p.ink)
        roughLine(f.pen, Offset(270f, GROUND), Offset(270f, 96f), p.ink, f.pen.strokeWidth * 1.5f)
        drawPadlock(f.pen, 270f, 104f, 24f, open = if (t in 3000L..5000L) 0f else 1f, tint = p.warning)
    }
}

// ---- ShieldDeflect ----

private const val DEFLECT_LOOP = 3900L
private val deflectPose =
    poseTrack(DEFLECT_LOOP) {
        for (k in 0..2) {
            val base = k * 1300L
            at(base, Poses.Brace)
            at(base + 760, Poses.BraceHit, Ease.Hold)
            at(base + 960, Poses.Brace)
        }
        at(DEFLECT_LOOP, Poses.Brace)
    }

/** A figure braces behind a shield; arrows fly in and bounce off in a shower of sparks (a session being refreshed). */
@Composable
fun ShieldDeflect(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_shield_deflect),
) {
    val guard = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 38f, 360f, 104f), Crop(60f, 36f, 230f, 102f), description, playing, staticAtMs = 700L) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        drawActor(f, guard, deflectPose, 130f, GROUND, 78f, true, Expression.Alert, Hat.Cap)
        val j = guard.joints
        val sx = j.frontHandX + 16f
        val sy = j.frontHandY - 2f
        val flash = bump(t % 1300L, 700L, 1000L)
        drawShield(f.pen, sx, sy, 62f, p.info, tick = 0f, crack = 0f, tickColor = p.success)
        if (flash > 0f) {
            for (i in 0..4) {
                val a = (-70f + i * 35f) * (PI / 180.0).toFloat()
                val len = 10f + 12f * flash
                roughLine(f.pen, Offset(sx + 24f, sy), Offset(sx + 24f + kotlin.math.cos(a) * len, sy + sin(a) * len), p.warning.copy(alpha = flash), f.pen.strokeWidth * 1.3f)
            }
        }
        for (k in 0..2) {
            val u = ((t + k * 433L) % 1300L) / 1300f
            val lane = sy + (k - 1) * 15f
            if (u < 0.6f) {
                val x = lerp(350f, sx + 26f, u / 0.6f)
                drawArrow(f.pen, Offset(x + 22f, lane), Offset(x, lane), p.danger)
            } else {
                val v = (u - 0.6f) / 0.4f
                val x = sx + 26f + v * 46f
                val y = lane - v * 52f + v * v * 70f
                drawBrokenEnvelope(f.pen, x, y, 16f, v * 240f, v * 6f, p.danger.copy(alpha = 1f - v))
            }
        }
        if (t % 1300L > 950L) drawPing(f.pen, sx + 26f, sy, 24f, between(t % 1300L, 950L, 1300L), p.success)
    }
}
