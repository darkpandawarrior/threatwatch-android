package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.FigureJoints
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Hat
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Pose
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Poses
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.RoughPen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawLantern
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawStickFigure
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.poseTrack
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val LAP_MS = 60_000L
private const val STANDING_AT = -60f
private const val HALF_TURN = 180f
private const val WALK_MS = 760L
private const val LIFT_RISE_MS = 200f
private const val LIFT_HOLD_MS = 900L
private const val LIFT_END_MS = 1_200L
private const val AIM_LOW = 70f
private const val AIM_HIGH = 160f

/** The arm that carries the lantern: out in front of him. */
private const val CARRY_UPPER = 58f
private const val CARRY_FORE = 22f

/**
 * Degrees round the dial where the guard is; 0 is three o'clock. Standing, a little past the top. Walking, he paces
 * the top half from side to side and back once a minute, so no room is kept under the dial for him.
 */
internal fun guardStation(
    playMs: Long,
    standing: Boolean,
): Float {
    if (standing) return STANDING_AT
    val at = playMs % LAP_MS
    val across = minOf(at, LAP_MS - at) / (LAP_MS / 2f)
    return across * HALF_TURN - HALF_TURN
}

/** True on the way across to the right, false on the way back. */
internal fun guardWalksRight(playMs: Long): Boolean = playMs % LAP_MS < LAP_MS / 2

/** How far the lantern is lifted, 0 to 1, [ageMs] after a story arrived. */
internal fun lanternLift(ageMs: Long): Float =
    when {
        ageMs <= 0L || ageMs >= LIFT_END_MS -> 0f
        ageMs <= LIFT_HOLD_MS -> (ageMs / LIFT_RISE_MS).coerceAtMost(1f)
        else -> (LIFT_END_MS - ageMs) / (LIFT_END_MS - LIFT_HOLD_MS).toFloat()
    }

/** The arm angle, from straight down, that points a lantern at something [dx], [dy] away, always visibly raised. */
internal fun lanternAim(
    dx: Float,
    dy: Float,
): Float = (atan2(abs(dx), dy) / (Math.PI.toFloat() / 180f)).coerceIn(AIM_LOW, AIM_HIGH)

private val walk = poseTrack(WALK_MS) { clip(0, WALK_MS, Poses.Walk) }

/** The guard on the rim of the watch dial, with his lantern in his hand. */
internal class WatchGuard {
    private val pen = RoughPen()
    private val joints = FigureJoints()
    private val pose = Pose(FloatArray(Pose.SIZE))

    /** What he is doing this frame. */
    class Stance(
        /** Degrees round the dial under his feet. */
        val station: Float,
        /** Milliseconds into his walk; a fixed value is a fixed step. */
        val stepMs: Long,
        /** Offline: feet together and the lantern dimmed. */
        val offline: Boolean,
        /** Where a new story's dot is, and how far the lantern is lifted to it. */
        val towards: Offset? = null,
        val lift: Float = 0f,
        val flicker: Float = 0.5f,
        val faceRight: Boolean = true,
    )

    fun DrawScope.draw(
        stance: Stance,
        radius: Float,
        height: Float,
        ink: Color,
        lamp: Color,
    ) {
        if (stance.offline) Poses.Idle.v.copyInto(pose.v) else walk.sampleInto(stance.stepMs, pose.v)
        pose.v[Pose.F_UP] = CARRY_UPPER
        pose.v[Pose.F_FORE] = CARRY_FORE
        pen.color = ink
        pen.roughness = 0.4f
        pen.strokeWidth = 2.dp.toPx()

        val degrees = stance.station
        val foot = center + Offset(cos(degrees.toRadians()), sin(degrees.toRadians())) * (radius + 1.dp.toPx())
        // The dot as he sees it: with his feet as the origin and his head up.
        val turn = -(degrees + 90f).toRadians()
        val target =
            stance.towards?.takeIf { stance.lift > 0f }?.let {
                val d = it - foot
                Offset(d.x * cos(turn) - d.y * sin(turn), d.x * sin(turn) + d.y * cos(turn))
            }
        var faceRight = stance.faceRight
        if (target != null) {
            faceRight = target.x >= 0f
            val aim = lanternAim(target.x, target.y + height * SHOULDER)
            pose.v[Pose.F_UP] = CARRY_UPPER + (aim - CARRY_UPPER) * stance.lift
            pose.v[Pose.F_FORE] = CARRY_FORE * (1f - stance.lift)
        }

        translate(foot.x, foot.y) {
            rotate(degrees + 90f, Offset.Zero) {
                drawStickFigure(pen, pose, joints, 0f, 0f, height, faceRight, hat = Hat.Cap)
                val size = height * LANTERN
                val lantern = Offset(joints.frontHandX, joints.frontHandY + size / 2f)
                if (target != null) {
                    drawLine(lamp.copy(alpha = 0.55f * stance.lift), lantern, target, 1.5.dp.toPx())
                }
                if (stance.offline) {
                    drawLantern(pen, lantern.x, lantern.y, size, 0f, lamp.copy(alpha = 0.18f), ink.copy(alpha = 0.45f))
                } else {
                    drawLantern(pen, lantern.x, lantern.y, size, stance.flicker, lamp, ink)
                }
            }
        }
    }

    private companion object {
        const val SHOULDER = 0.62f
        const val LANTERN = 0.24f
    }
}
