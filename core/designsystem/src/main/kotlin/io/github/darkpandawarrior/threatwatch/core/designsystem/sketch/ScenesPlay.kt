package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val GROUND = 130f

// ---- ChaosMonkey ----

/** A gremlin on a mission snips a cable strung between two poles and cackles: debug failure injection is on. */
@Composable
fun ChaosMonkey(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_chaos_monkey),
) {
    SketchStage(modifier.fillMaxWidth().height(110.dp), 360f, 110f, description, playing, staticAtMs = 120L, designTop = 34f) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        roughLine(f.pen, Offset(36f, GROUND), Offset(36f, 74f), p.ink, f.pen.strokeWidth * 1.6f)
        roughLine(f.pen, Offset(344f, GROUND), Offset(344f, 74f), p.ink, f.pen.strokeWidth * 1.6f)
        val snip = 0.5f + 0.5f * sin(2f * PI.toFloat() * phase(t, 450L))
        val flicker = (1f - snip).let { it * it * it } * (0.6f + 0.4f * sin(t * 0.04f))
        drawCable(f.pen, 190f, 82f, 220f, flicker, p.warning)
        val hop = abs(sin(2f * PI.toFloat() * phase(t, 1400L))).let { if (it > 0.8f) (it - 0.8f) * 40f else 0f }
        drawGremlin(f.pen, 222f, GROUND - hop, 86f, snip, false, p.danger)
        if (flicker > 0.25f) drawExclaim(f.pen, 262f, 62f, 14f, p.warning.copy(alpha = flicker))
    }
}

// ---- ShushCamera ----

private const val SHUSH_LOOP = 6000L
private val shushPose =
    poseTrack(SHUSH_LOOP) {
        at(0, Poses.Shush)
        at(1500, Poses.Shush)
        at(1900, Poses.Reach)
        at(3400, Poses.Reach)
        at(3900, Poses.Shush)
        at(5300, Poses.Shush)
        at(5800, Poses.Idle)
        at(6000, Poses.Shush)
    }

/** A figure puts a finger to its lips and reaches up to blank out a security camera: the TLP:RED screen protection. */
@Composable
fun ShushCamera(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_shush_camera),
) {
    val actor = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 10f, 360f, 132f), Crop(170f, 10f, 190f, 130f), description, playing, staticAtMs = 600L) { f ->
        val p = f.palette
        val t = f.timeMs % SHUSH_LOOP
        drawGround(f.pen, GROUND, 6f, 354f)
        val covered = (between(t, 2400L, 2800L) - between(t, 5600L, 5900L)).coerceIn(0f, 1f)
        drawCamera(f.pen, 300f, 54f, 92f, covered, p.danger)
        drawActor(f, actor, shushPose, 232f, GROUND, 80f, true, if (t in 1900L..3400L) Expression.Alert else Expression.Neutral, Hat.Fedora)
        val j = actor.joints
        if (t < 1700L || t in 3900L..5400L) {
            for (i in 0..2) {
                val a = (-25f + i * 25f) * (PI / 180.0).toFloat()
                val r0 = 10f + i * 2f
                val r1 = 17f + i * 3f
                val alpha = 0.45f + 0.4f * sin(t * 0.01f + i)
                roughLine(f.pen, Offset(j.headX + 22f + cos(a) * r0, j.headY + 8f + sin(a) * r0), Offset(j.headX + 22f + cos(a) * r1, j.headY + 8f + sin(a) * r1), p.warning.copy(alpha = alpha), f.pen.strokeWidth)
            }
        }
    }
}

// ---- BugHunt ----

private const val BUG_LOOP = 6400L
private val bugX =
    floatTrack(BUG_LOOP) {
        at(0, 70f)
        at(1000, 210f, Ease.Linear)
        at(1500, 150f, Ease.Linear)
        at(2600, 300f, Ease.Linear)
        at(3400, 250f, Ease.Linear)
        at(4600, 80f, Ease.Linear)
        at(5400, 140f, Ease.Linear)
        at(6400, 70f, Ease.Linear)
    }
private val chaseClip = PoseClip(listOf(Poses.Run.keys[0], Poses.SwingNetBack, Poses.Run.keys[1], Poses.SwingNetFwd), 1200L)
private val chasePose = poseTrack(BUG_LOOP) { clip(0, BUG_LOOP, chaseClip) }

/** A figure chases a scuttling bug around with a net and keeps just missing: the loading / refreshing scene. */
@Composable
fun BugHunt(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_bug_hunt),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(108.dp), 360f, 108f, description, playing, staticAtMs = 900L, designTop = 34f) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        val bx = bugX.sample(t)
        val bugRight = bugX.sample(t + 60L) >= bx
        val hop = abs(sin(t * 0.012f)) * 6f
        drawBug(f.pen, bx, GROUND - 16f - hop, 44f, t * 0.03f, bugRight, p.danger)
        val figX = bugX.sample(t - 520L)
        val right = bugX.sample(t - 460L) >= figX
        drawActor(f, actor, chasePose, figX, GROUND, 74f, right, Expression.Alert, Hat.None)
        val j = actor.joints
        val dir = if (right) 1f else -1f
        drawNet(f.pen, j.frontHandX + dir * 40f, j.frontHandY - 6f, 46f, if (right) -15f else 195f)
    }
}

// ---- ShieldDrawOn ----

private const val SHIELD_LOOP = 5200L

/** A shield sketches itself in pencil order, hatches in, then a check mark ticks on: the splash / success mark. */
@Composable
fun ShieldDrawOn(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_shield_draw_on),
) {
    SketchStage(modifier.fillMaxWidth().height(160.dp), 200f, 160f, description, playing, staticAtMs = 3600L) { f ->
        val p = f.palette
        val t = f.timeMs % SHIELD_LOOP
        val fade = 1f - between(t, 4600L, 5200L)
        val c = Offset(100f, 80f)
        val s = 1.15f
        val outline = drawOnFraction(t, 0L, 1500L)
        val hatch = between(t, 1500L, 2100L) * fade
        hachureFill(f.pen, Shapes.Shield, c, s, p.accent.copy(alpha = 0.55f * hatch))
        roughPathOn(f.pen, Shapes.Shield, outline, c, s, p.ink.copy(alpha = p.ink.alpha * fade), f.pen.strokeWidth * 1.3f)
        val tick = drawOnFraction(t, 2300L, 600L)
        if (tick > 0f) roughPathOn(f.pen, Shapes.Tick, tick, c, s, p.success.copy(alpha = fade), f.pen.strokeWidth * 2.2f)
        val spark = bump(t, 2900L, 3700L)
        if (spark > 0f) {
            for (i in 0..7) {
                val a = (i * 45f + 22f) * (PI / 180.0).toFloat()
                val r0 = 66f * s
                roughLine(f.pen, Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * (r0 + 14f * spark), c.y + sin(a) * (r0 + 14f * spark)), p.success.copy(alpha = spark * fade), f.pen.strokeWidth * 1.2f)
            }
        }
    }
}

// ---- Onboarding trio ----

private const val WATCH_LOOP = 9000L
private val binocLook = pose(lean = 4f, head = -10f, frontArm = 150f, frontForearm = 118f, backArm = 142f, backForearm = 120f)
private val watchPose =
    poseTrack(WATCH_LOOP) {
        at(0, Poses.Binoculars)
        at(1800, binocLook)
        at(3600, Poses.Binoculars)
        at(4400, Poses.Binoculars)
        at(5600, binocLook)
        at(6600, Poses.Binoculars)
        at(7000, Poses.Point)
        at(8600, Poses.Point)
        at(9000, Poses.Binoculars)
    }
private val watchFace =
    floatTrack(WATCH_LOOP) {
        at(0, 1f)
        at(4500, -1f, Ease.Hold)
        at(6800, 1f, Ease.Hold)
        at(9000, 1f, Ease.Hold)
    }
private val bugCreep =
    floatTrack(WATCH_LOOP) {
        at(0, 400f)
        at(6400, 400f)
        at(8600, 250f, Ease.Linear)
        at(9000, 250f)
    }

/** A sentinel on a watch tower sweeps the horizon with binoculars, spots a bug creeping in and points it out: onboarding "watch". */
@Composable
fun OnboardWatch(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_onboard_watch),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(200.dp), 360f, 200f, description, playing, staticAtMs = 1800L) { f ->
        val p = f.palette
        val t = f.timeMs % WATCH_LOOP
        val ground = 186f
        drawGround(f.pen, ground, 6f, 354f)
        drawCloud(f.pen, ((f.timeMs * 0.012f) % 420f) - 30f, 38f, 54f, p.info)
        drawCloud(f.pen, 360f - ((f.timeMs * 0.007f) % 420f), 64f, 38f, p.info)
        val platform = ground - drawTower(f.pen, 120f, ground, 112f)
        drawFlag(f.pen, 150f, platform + 26f, 56f, (t / 320L) % 2L == 0L, p.danger)
        drawPing(f.pen, 120f, platform - 10f, 80f, phase(t, 2400L), p.accent.copy(alpha = 0.7f))
        drawActor(f, actor, watchPose, 120f, platform, 60f, watchFace.sample(f.timeMs) > 0f, if (t in 6800L..8700L) Expression.Alert else Expression.Neutral, Hat.Cap)
        val bx = bugCreep.sample(f.timeMs)
        if (bx < 399f) drawBug(f.pen, bx, ground - 14f, 38f, t * 0.03f, false, p.danger)
        if (t in 7000L..8700L) drawExclaim(f.pen, actor.joints.headX, actor.joints.headY - 22f, 16f, p.warning)
    }
}

private const val SUBSCRIBE_LOOP = 8200L
private val hammerClip = PoseClip(listOf(Poses.Hammer, Poses.HammerHit), 800L)
private val subscribePose =
    poseTrack(SUBSCRIBE_LOOP) {
        clip(0, 6800, hammerClip)
        at(7100, Poses.Cheer)
        at(8200, Poses.Cheer)
    }

/** A figure pins sticky notes to a board while a clock ticks along: onboarding "subscribe". */
@Composable
fun OnboardSubscribe(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_onboard_subscribe),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(200.dp), 360f, 200f, description, playing, staticAtMs = 5600L) { f ->
        val p = f.palette
        val t = f.timeMs % SUBSCRIBE_LOOP
        val ground = 182f
        drawGround(f.pen, ground, 6f, 354f)
        val notes = (t / 1700L).toInt().coerceAtMost(4)
        drawBoard(f.pen, 268f, 96f, 112f, 84f, notes, p.warning)
        drawClock(f.pen, 328f, 28f, 18f, f.timeMs * 4L)
        drawActor(f, actor, subscribePose, 168f, ground, 86f, true, if (t > 6800L) Expression.Happy else Expression.Neutral, Hat.Hardhat)
        if (t < 7000L) {
            val j = actor.joints
            roughLine(f.pen, Offset(j.frontHandX, j.frontHandY), Offset(j.frontHandX + 9f, j.frontHandY - 11f), p.ink, f.pen.strokeWidth * 1.6f)
            roughRect(f.pen, Offset(j.frontHandX + 4f, j.frontHandY - 17f), Size(11f, 6f), p.accent, f.pen.strokeWidth)
        }
    }
}

private const val NOTIFY_LOOP = 6000L
private val notifyPose =
    poseTrack(NOTIFY_LOOP) {
        at(0, pose(head = -12f))
        at(2000, Poses.CatchPlane)
        at(2800, Poses.CatchPlane)
        at(3200, Poses.Crouch)
        at(3500, Poses.Jump)
        at(4100, Poses.Cheer)
        at(5400, Poses.Cheer)
        at(5800, Poses.Idle)
        at(6000, pose(head = -12f))
    }

/** A paper-plane notification glides in and lands in a figure's hands, who jumps for joy: onboarding "notify". */
@Composable
fun OnboardNotify(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_onboard_notify),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(200.dp), 360f, 200f, description, playing, staticAtMs = 2900L) { f ->
        val p = f.palette
        val t = f.timeMs % NOTIFY_LOOP
        val ground = 182f
        drawGround(f.pen, ground, 6f, 354f)
        drawActor(f, actor, notifyPose, 250f, ground, 86f, false, if (t < 2800L) Expression.Alert else Expression.Happy, Hat.None)
        val j = actor.joints
        val fade = 1f - between(t, 5400L, 6000L)
        val tint = p.accent.copy(alpha = p.accent.alpha * fade)
        val ink = p.ink.copy(alpha = p.ink.alpha * fade)
        if (t < 2800L) {
            val u = between(t, 150L, 2800L).let { it * it * (3f - 2f * it) }
            val endX = 250f - 26f
            val endY = ground - 60f
            val x0 = 20f
            val y0 = 30f
            val cx = 90f
            val cy = 150f
            fun bx(v: Float) = (1 - v) * (1 - v) * x0 + 2 * v * (1 - v) * cx + v * v * endX
            fun by(v: Float) = (1 - v) * (1 - v) * y0 + 2 * v * (1 - v) * cy + v * v * endY
            for (i in 1..7) {
                val v = (u - i * 0.045f).coerceAtLeast(0f)
                if (u > 0f) drawCircle(p.ink.copy(alpha = 0.5f - i * 0.06f), f.pen.strokeWidth * 0.8f, Offset(bx(v), by(v)))
            }
            val ang = kotlin.math.atan2(by((u + 0.02f).coerceAtMost(1f)) - by(u), bx((u + 0.02f).coerceAtMost(1f)) - bx(u)) * 57.29578f
            drawPlane(f.pen, bx(u), by(u), 34f, ang, p.accent)
        } else {
            drawPlane(f.pen, j.frontHandX - 4f, j.frontHandY - 8f, 34f, 200f, tint, ink)
            if (t < 3500L) drawPing(f.pen, j.frontHandX, j.frontHandY, 34f, between(t, 2800L, 3500L), p.accent)
        }
    }
}
