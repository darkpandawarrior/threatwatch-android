package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.rememberMotionClock
import kotlin.math.PI
import kotlin.math.sin

private const val GROUND = 130f

// ---- OfflineUmbrella ----

private const val UMBRELLA_LOOP = 5000L
private val shelterLook = pose(head = -14f, lean = -2f, frontArm = 138f, frontForearm = -6f, backArm = 10f)
private val umbrellaPose =
    poseTrack(UMBRELLA_LOOP) {
        at(0, Poses.ShelterHold)
        at(1500, shelterLook)
        at(2600, shelterLook)
        at(3600, Poses.ShelterHold)
        at(5000, Poses.ShelterHold)
    }

/** A figure keeps dry under an umbrella while broken messages and rain fall: the offline banner. */
@Composable
fun OfflineUmbrella(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_offline_umbrella),
) {
    val actor = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 3f, 360f, 139f), Crop(60f, 3f, 260f, 135f), description, playing, staticAtMs = 900L) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        drawCloud(f.pen, 104f, 38f, 62f, p.info)
        roughLine(f.pen, Offset(74f, 20f), Offset(132f, 56f), p.danger, f.pen.strokeWidth * 1.5f)
        val looped = t % UMBRELLA_LOOP
        drawActor(f, actor, umbrellaPose, 190f, GROUND, 78f, true, if (looped in 1500L..3600L) Expression.Worried else Expression.Neutral, Hat.None)
        val j = actor.joints
        val size = 92f
        val s = size / 100f
        val ucx = j.frontHandX
        val ucy = j.frontHandY - 20f * s
        val top = ucy - 42f * s
        drawUmbrella(f.pen, ucx, ucy, size, 3f * sin(t * 0.002f), p.accent)
        for (i in 0..16) {
            val x = 12f + i * 21f
            val y = ((t * 0.3f + i * 53f) % 148f) - 16f
            val shielded = kotlin.math.abs(x - ucx) < 50f * s && y > top - 2f && y < ucy + 52f * s
            if (shielded) continue
            if (i % 4 == 0) {
                drawBrokenEnvelope(f.pen, x, y, 11f, y * 2.2f, 3f + 2f * sin(y * 0.1f), p.danger.copy(alpha = 0.85f))
            } else {
                drawDrop(f.pen, x, y, 9f, p.info)
            }
        }
    }
}

// ---- WireFixer ----

private const val WIRE_LOOP = 7600L
private val fixClip = PoseClip(listOf(Poses.FixKneel, Poses.FixPull), 900L)
private val wirePose =
    poseTrack(WIRE_LOOP) {
        clip(0, 4200, fixClip)
        at(4600, Poses.Cheer)
        at(6200, Poses.Cheer)
        at(6500, Poses.Idle)
        at(6900, Poses.FixKneel)
        at(7600, Poses.FixKneel)
    }

/** A figure kneels over a sparking cable and splices it; it holds, cheers, then something nibbles it again: the error-with-retry scene. */
@Composable
fun WireFixer(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_wire_fixer),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(114.dp), 360f, 114f, description, playing, staticAtMs = 2000L, designTop = 28f) { f ->
        val p = f.palette
        val t = f.timeMs % WIRE_LOOP
        drawGround(f.pen, GROUND, 6f, 354f)
        val broken = t < 4300L || t > 6700L
        val flicker = if (broken) (0.5f + 0.5f * sin(t * 0.035f)).let { it * it } else 0f
        val cableY = GROUND - 10f
        drawCable(f.pen, 262f, cableY, 130f, flicker, p.warning)
        if (!broken) {
            roughLine(f.pen, Offset(262f - 8f * 130f / 120f, cableY), Offset(262f + 10f * 130f / 120f, cableY + 2f), p.success, f.pen.strokeWidth * 2f)
            drawPing(f.pen, 262f, cableY, 40f, between(t, 4300L, 5600L), p.success)
        }
        val expr = if (t in 4400L..6300L) Expression.Happy else Expression.Worried
        drawActor(f, actor, wirePose, 176f, GROUND, 78f, true, expr, Hat.Hardhat)
    }
}

// ---- AlarmBell ----

private const val BELL_PERIOD = 520L
private const val CLOSE_LEFT = 104f
private const val CLOSE_WIDTH = 210f

/** The widest ring round the bell that stays inside the stage, above it and to its right. */
private const val BELL_PING = 48f
private val bellPose = poseTrack(3120) { clip(0, 3120, Poses.RingBell) }

/** A figure heaves a bell rope; the bell swings, sound marks flash and a radar ping rolls out behind: the alerts header. */
@Composable
fun AlarmBell(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_alarm_bell),
    close: Boolean = false,
) {
    val actor = remember { Actor() }
    val motion = rememberMotionClock(playing)
    // [close] crops to the guard and the bell, so he is large where there is little room.
    SketchStage(
        modifier.fillMaxWidth().height(116.dp),
        if (close) CLOSE_WIDTH else 360f,
        116f,
        description,
        playing,
        staticAtMs = 300L,
        designLeft = if (close) CLOSE_LEFT else 0f,
        designTop = 26f,
        motion = motion,
        restMs = SKETCH_PLAY_MS,
    ) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        drawPing(f.pen, 262f, 76f, BELL_PING, phase(t, 1560L), p.danger)
        drawDish(f.pen, 62f, 78f, 70f, 14f * sin(t * 0.0015f), p.ink.copy(alpha = 0.6f))
        val swing = 26f * sin(2f * PI.toFloat() * phase(t, BELL_PERIOD))
        drawBell(f.pen, 262f, 78f, 84f, swing, ringing = 0.6f + 0.4f * sin(t * 0.03f), tint = p.warning)
        drawActor(f, actor, bellPose, 150f, GROUND, 78f, true, Expression.Alert, Hat.Cap)
        val j = actor.joints
        roughLine(f.pen, Offset(j.frontHandX, j.frontHandY), Offset(248f, 106f), p.ink.copy(alpha = 0.7f), f.pen.strokeWidth * 0.9f)
    }
}

// ---- AllClearWave ----

private val allClearPose = poseTrack(5200) { clip(0, 5200, Poses.Wave) }

/** A figure waves cheerfully beside a radar whose beam sweeps an empty screen: no matches. */
@Composable
fun AllClearWave(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    description: String? = stringResource(R.string.sketch_all_clear),
) {
    val actor = remember { Actor() }
    SketchStage(modifier.fillMaxWidth().height(130.dp), 360f, 130f, description, playing, staticAtMs = 700L, designTop = 12f) { f ->
        val p = f.palette
        val t = f.timeMs
        drawGround(f.pen, GROUND, 6f, 354f)
        drawRadarScope(f.pen, 262f, 80f, 46f, (t * 0.12f) % 360f, p.success)
        roughLine(f.pen, Offset(262f, 126f), Offset(262f, GROUND), p.ink, f.pen.strokeWidth * 1.4f)
        val tick = drawOnFraction(t % 2600L, 300L, 500L) * (1f - between(t % 2600L, 2000L, 2500L))
        if (tick > 0f) roughPathOn(f.pen, Shapes.Tick, tick, Offset(262f, 18f), 0.4f, p.success, f.pen.strokeWidth * 1.8f)
        drawActor(f, actor, allClearPose, 130f, GROUND, 78f, true, Expression.Happy, Hat.Cap)
    }
}

// ---- SweepToBin ----

private const val SWEEP_LOOP = 7000L
private val sweepPose =
    poseTrack(SWEEP_LOOP) {
        clip(0, 3200, Poses.Sweep)
        at(3500, Poses.Idle)
        at(4300, Poses.Point)
        at(5400, Poses.Cheer)
        at(5900, Poses.Idle)
        at(7000, Poses.Idle)
    }

/** A figure sweeps a card across the floor into a bin; later the card pops back out: delete and undo. */
@Composable
fun SweepToBin(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    compact: Boolean = false,
    description: String? = stringResource(R.string.sketch_sweep_to_bin),
) {
    val actor = remember { Actor() }
    SceneStage(modifier, compact, Crop(0f, 36f, 360f, 106f), Crop(60f, 36f, 290f, 106f), description, playing, staticAtMs = 1500L) { f ->
        val p = f.palette
        val t = f.timeMs % SWEEP_LOOP
        drawGround(f.pen, GROUND, 6f, 354f)
        val binX = 300f
        val lid = (between(t, 2700L, 3000L) - between(t, 3700L, 4000L)) + (between(t, 4300L, 4600L) - between(t, 5600L, 5900L))
        drawBin(f.pen, binX, GROUND - 28f, 70f, lid.coerceIn(0f, 1f), p.info)
        drawActor(f, actor, sweepPose, 100f, GROUND, 78f, true, if (t in 4300L..5900L) Expression.Happy else Expression.Neutral, Hat.None)
        val j = actor.joints
        val broom = Offset(j.frontHandX + 14f, j.frontHandY + 30f)
        if (t < 3500L) {
            drawBroom(f.pen, broom.x, broom.y, 50f, -25f, p.warning)
            if (t < 3200L) drawDust(f.pen, broom.x + 6f, GROUND, 22f, phase(t, 700L), p.ink.copy(alpha = 0.6f))
        }
        // Card position: pushed along, dropped in, then tossed back out.
        var cx = 150f
        var cy = GROUND - 12f
        var scale = 1f
        when {
            t < 3000L -> cx = lerp(150f, 262f, between(t, 0L, 3000L))
            t < 3700L -> {
                val u = between(t, 3000L, 3700L)
                cx = lerp(262f, binX, u)
                cy = lerp(GROUND - 12f, GROUND - 52f, sin(u * PI.toFloat() * 0.5f)) + u * u * 40f
                scale = 1f - u * 0.5f
            }
            t < 4600L -> scale = 0f
            t < 5700L -> {
                val u = between(t, 4600L, 5700L)
                cx = lerp(binX, 150f, u)
                cy = GROUND - 12f - 70f * sin(u * PI.toFloat())
                scale = 0.5f + 0.5f * u
            }
            else -> cx = 150f
        }
        if (scale > 0f) {
            val w = 34f * scale
            val h = 24f * scale
            roughRect(f.pen, Offset(cx - w / 2f, cy - h / 2f), androidx.compose.ui.geometry.Size(w, h), p.ink, f.pen.strokeWidth)
            for (i in 0..2) roughLine(f.pen, Offset(cx - w * 0.35f, cy - h * 0.25f + i * h * 0.25f), Offset(cx + w * (0.35f - i * 0.1f), cy - h * 0.25f + i * h * 0.25f), p.accent.copy(alpha = 0.8f), f.pen.strokeWidth * 0.7f)
        }
        if (t in 4600L..5000L) drawPing(f.pen, binX, GROUND - 52f, 30f, between(t, 4600L, 5000L), p.success)
    }
}
