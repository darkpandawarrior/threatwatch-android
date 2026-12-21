package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MotionTokens
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A stick-figure pose as joint angles in degrees, for a figure facing right (facing left mirrors it).
 * Limb angles are measured from straight down, positive swinging forward: 0 = hanging, 90 = pointing
 * forward, 180 = straight up. A forearm angle is relative to its upper arm (positive bends the hand
 * up and forward); a knee value is how far the shin folds back behind the thigh.
 *
 * "Back" limbs are the far side of the body, drawn lighter; "front" limbs the near side.
 * [lift] raises the whole body (hops, jumps) in figure heights. Standing height is solved from the legs,
 * so crouching and sitting need no hip offset: the lowest foot always rests on the ground.
 *
 * The backing array is mutable only so [PoseAnimator] can animate in place; treat any other [Pose] as immutable.
 */
class Pose(
    internal val v: FloatArray,
) {
    val lean: Float get() = v[LEAN]
    val head: Float get() = v[HEAD]
    val lift: Float get() = v[LIFT]

    fun lerp(
        to: Pose,
        f: Float,
    ): Pose {
        val out = FloatArray(SIZE)
        lerpInto(this.v, to.v, f, out)
        return Pose(out)
    }

    override fun equals(other: Any?): Boolean = other is Pose && v.contentEquals(other.v)

    override fun hashCode(): Int = v.contentHashCode()

    companion object {
        const val LEAN = 0
        const val HEAD = 1
        const val B_UP = 2
        const val B_FORE = 3
        const val F_UP = 4
        const val F_FORE = 5
        const val B_THIGH = 6
        const val B_KNEE = 7
        const val F_THIGH = 8
        const val F_KNEE = 9
        const val LIFT = 10
        const val SIZE = 11

        internal fun lerpInto(
            a: FloatArray,
            b: FloatArray,
            f: Float,
            out: FloatArray,
        ) {
            for (i in 0 until SIZE) out[i] = a[i] + (b[i] - a[i]) * f
        }
    }
}

/** Builds a [Pose]; defaults are a relaxed standing pose, so a pose lists only what differs. */
fun pose(
    lean: Float = 0f,
    head: Float = 0f,
    backArm: Float = 6f,
    backForearm: Float = 8f,
    frontArm: Float = -6f,
    frontForearm: Float = 8f,
    backThigh: Float = -3f,
    backKnee: Float = 0f,
    frontThigh: Float = 3f,
    frontKnee: Float = 0f,
    lift: Float = 0f,
): Pose = Pose(floatArrayOf(lean, head, backArm, backForearm, frontArm, frontForearm, backThigh, backKnee, frontThigh, frontKnee, lift))

/** A looping set of key poses (a walk cycle is four) stepped evenly over [periodMs]. */
class PoseClip(
    val keys: List<Pose>,
    val periodMs: Long,
)

/** The pose library: data only. Scenes compose these into timelines. */
object Poses {
    val Idle = pose()
    val IdleInhale = pose(lean = 2f, head = -3f, backArm = 9f, frontArm = -9f)
    val Breathe = PoseClip(listOf(Idle, IdleInhale), 2400L)

    private val walk1 = pose(lean = 4f, backArm = 30f, backForearm = 18f, frontArm = -28f, frontForearm = 6f, backThigh = -22f, backKnee = 16f, frontThigh = 26f, frontKnee = 4f)
    private val walk2 = pose(lean = 4f, backArm = 8f, backForearm = 10f, frontArm = -6f, frontForearm = 8f, backThigh = 12f, backKnee = 50f, frontThigh = -4f, frontKnee = 0f, lift = 0.015f)
    private val walk3 = pose(lean = 4f, backArm = -28f, backForearm = 6f, frontArm = 30f, frontForearm = 18f, backThigh = 26f, backKnee = 4f, frontThigh = -22f, frontKnee = 16f)
    private val walk4 = pose(lean = 4f, backArm = -6f, backForearm = 8f, frontArm = 8f, frontForearm = 10f, backThigh = -4f, backKnee = 0f, frontThigh = 12f, frontKnee = 50f, lift = 0.015f)
    val Walk = PoseClip(listOf(walk1, walk2, walk3, walk4), 760L)

    private val run1 = pose(lean = 18f, head = -8f, backArm = 70f, backForearm = 80f, frontArm = -55f, frontForearm = 70f, backThigh = -38f, backKnee = 45f, frontThigh = 55f, frontKnee = 75f, lift = 0.05f)
    private val run2 = pose(lean = 18f, head = -8f, backArm = -55f, backForearm = 70f, frontArm = 70f, frontForearm = 80f, backThigh = 55f, backKnee = 75f, frontThigh = -38f, frontKnee = 45f, lift = 0.05f)
    val Run = PoseClip(listOf(run1, run2), 440L)

    val LookLeft = pose(head = -14f, frontArm = 150f, frontForearm = 105f, backArm = 4f)
    val LookRight = pose(head = 16f, frontArm = 150f, frontForearm = 105f, backArm = 4f, lean = 3f)
    val Shade = LookRight
    val Peer = pose(lean = 14f, head = 10f, frontArm = 82f, frontForearm = 14f, backArm = 30f, backForearm = 55f, frontThigh = 14f, frontKnee = 14f, backThigh = -10f, backKnee = 8f)
    val PeerLow = pose(lean = 30f, head = 14f, frontArm = 55f, frontForearm = 10f, backArm = 20f, backForearm = 60f, frontThigh = 24f, frontKnee = 26f, backThigh = -14f, backKnee = 12f)
    val ShieldUp = pose(lean = 6f, frontArm = 98f, frontForearm = 8f, backArm = 80f, backForearm = 22f, frontThigh = 20f, frontKnee = 15f, backThigh = -18f, backKnee = 10f)
    val Brace = pose(lean = 16f, head = 8f, frontArm = 108f, frontForearm = 6f, backArm = 100f, backForearm = 14f, frontThigh = 34f, frontKnee = 40f, backThigh = -26f, backKnee = 24f)
    val BraceHit = pose(lean = 7f, head = 3f, frontArm = 102f, frontForearm = 6f, backArm = 94f, backForearm = 14f, frontThigh = 30f, frontKnee = 36f, backThigh = -26f, backKnee = 22f)
    val Push = pose(lean = 25f, head = 4f, frontArm = 100f, frontForearm = 2f, backArm = 96f, backForearm = 4f, frontThigh = 30f, frontKnee = 42f, backThigh = -36f, backKnee = 4f)

    private val sweepA = pose(lean = 15f, head = 8f, frontArm = 62f, frontForearm = 22f, backArm = 46f, backForearm = 34f, frontThigh = 12f, frontKnee = 8f, backThigh = -10f)
    private val sweepB = pose(lean = 12f, head = 6f, frontArm = 26f, frontForearm = 14f, backArm = 14f, backForearm = 22f, frontThigh = 6f, backThigh = -6f)
    val Sweep = PoseClip(listOf(sweepA, sweepB), 700L)

    private val bellA = pose(frontArm = 142f, frontForearm = 14f, backArm = 32f, backForearm = 105f, lean = -3f)
    private val bellB = pose(frontArm = 130f, frontForearm = -14f, backArm = 32f, backForearm = 105f, lean = 4f)
    val RingBell = PoseClip(listOf(bellA, bellB), 520L)

    val Sit = pose(lean = 6f, frontThigh = 88f, frontKnee = 88f, backThigh = 84f, backKnee = 86f, frontArm = 28f, frontForearm = 70f, backArm = 20f, backForearm = 72f)
    val TypeSitA = pose(lean = 10f, head = 8f, frontThigh = 88f, frontKnee = 88f, backThigh = 84f, backKnee = 86f, frontArm = 42f, frontForearm = 52f, backArm = 36f, backForearm = 58f)
    val TypeSitB = pose(lean = 10f, head = 8f, frontThigh = 88f, frontKnee = 88f, backThigh = 84f, backKnee = 86f, frontArm = 38f, frontForearm = 60f, backArm = 40f, backForearm = 50f)
    val Type = PoseClip(listOf(TypeSitA, TypeSitB), 300L)
    val SleepSit = pose(lean = 30f, head = 30f, frontThigh = 88f, frontKnee = 88f, backThigh = 84f, backKnee = 86f, frontArm = 36f, frontForearm = 100f, backArm = 28f, backForearm = 104f)
    val SleepSitBreath = pose(lean = 34f, head = 32f, frontThigh = 88f, frontKnee = 88f, backThigh = 84f, backKnee = 86f, frontArm = 36f, frontForearm = 100f, backArm = 28f, backForearm = 104f)
    val Sleep = PoseClip(listOf(SleepSit, SleepSitBreath), 2600L)
    val Startle = pose(lean = -10f, head = -8f, frontArm = 120f, frontForearm = 30f, backArm = 110f, backForearm = 26f, frontThigh = 8f, backThigh = -14f, lift = 0.1f)
    val Stretch = pose(lean = -8f, head = -10f, frontArm = 150f, frontForearm = 22f, backArm = 130f, backForearm = 26f, frontThigh = 8f, backThigh = -8f)
    val Yawn = pose(lean = -3f, head = -6f, frontArm = 150f, frontForearm = 120f, backArm = 6f)

    private val waveA = pose(frontArm = 138f, frontForearm = 30f)
    private val waveB = pose(frontArm = 138f, frontForearm = -24f)
    val Wave = PoseClip(listOf(waveA, waveB), 520L)
    val Crouch = pose(lean = 14f, frontArm = -30f, backArm = -26f, frontThigh = 44f, frontKnee = 74f, backThigh = 36f, backKnee = 70f)
    val Jump = pose(lean = -4f, frontArm = 148f, frontForearm = 20f, backArm = 128f, backForearm = 24f, frontThigh = 14f, frontKnee = 26f, backThigh = -14f, backKnee = 22f, lift = 0.2f)
    val Cheer = pose(head = -6f, frontArm = 148f, frontForearm = 18f, backArm = 128f, backForearm = 22f, frontThigh = 8f, backThigh = -8f)
    val Shush = pose(head = 4f, frontArm = 34f, frontForearm = 128f, backArm = 12f, backForearm = 14f)
    val Point = pose(lean = 3f, frontArm = 96f, frontForearm = 0f, backArm = 6f)
    val Shrug = pose(head = -6f, frontArm = 36f, frontForearm = 62f, backArm = 40f, backForearm = 58f)
    val Cower = pose(lean = 22f, head = 18f, frontArm = 140f, frontForearm = 120f, backArm = 130f, backForearm = 110f, frontThigh = 30f, frontKnee = 50f, backThigh = 18f, backKnee = 44f)
    val Binoculars = pose(lean = 4f, head = 4f, frontArm = 150f, frontForearm = 118f, backArm = 142f, backForearm = 120f)
    val ShelterHold = pose(head = -4f, frontArm = 138f, frontForearm = -6f, backArm = 8f, backForearm = 10f)
    val FixKneel = pose(lean = 32f, head = 16f, frontArm = 48f, frontForearm = 42f, backArm = 34f, backForearm = 54f, frontThigh = 60f, frontKnee = 85f, backThigh = 24f, backKnee = 95f)
    val FixPull = pose(lean = 38f, head = 18f, frontArm = 62f, frontForearm = 30f, backArm = 40f, backForearm = 48f, frontThigh = 60f, frontKnee = 85f, backThigh = 24f, backKnee = 95f)
    val Hammer = pose(lean = 6f, frontArm = 136f, frontForearm = 20f, backArm = 90f, backForearm = 10f)
    val HammerHit = pose(lean = 10f, frontArm = 108f, frontForearm = -4f, backArm = 90f, backForearm = 10f)
    val CatchPlane = pose(lean = 6f, head = -6f, frontArm = 66f, frontForearm = 46f, backArm = 60f, backForearm = 50f)
    val SwingNetBack = pose(lean = -6f, frontArm = 146f, frontForearm = 30f, backArm = 130f, backForearm = 40f, frontThigh = 18f, frontKnee = 12f, backThigh = -16f, backKnee = 10f)
    val SwingNetFwd = pose(lean = 24f, frontArm = 66f, frontForearm = 8f, backArm = 56f, backForearm = 12f, frontThigh = 30f, frontKnee = 24f, backThigh = -22f, backKnee = 10f)
    val Reach = pose(lean = 4f, head = -8f, frontArm = 122f, frontForearm = 10f, backArm = 8f)
    val Heave = pose(lean = 10f, head = 4f, frontArm = 70f, frontForearm = 60f, backArm = 60f, backForearm = 60f)
    val HeaveBack = pose(lean = 2f, head = 2f, frontArm = 100f, frontForearm = 50f, backArm = 90f, backForearm = 55f)
}

/**
 * Springs a pose toward a target at display rate, using the M3 expressive spatial spring from
 * [MotionTokens]. Write the target into [target] each frame (a track's `sampleInto`), then call [update].
 */
class PoseAnimator(
    private val damping: Float = SPRING_DAMPING,
    private val stiffness: Float = SPRING_STIFFNESS,
) {
    val target = FloatArray(Pose.SIZE)
    val current = Pose(FloatArray(Pose.SIZE))
    private val velocity = FloatArray(Pose.SIZE)
    private var lastMs = Long.MIN_VALUE

    /** Advance to [timeMs]. [snap] jumps straight to the target (reduced motion, first frame, big time gaps). */
    fun update(
        timeMs: Long,
        snap: Boolean = false,
    ) {
        val dtMs = if (lastMs == Long.MIN_VALUE) Long.MAX_VALUE else timeMs - lastMs
        lastMs = timeMs
        if (snap || dtMs > MAX_STEP_MS) {
            target.copyInto(current.v)
            velocity.fill(0f)
            return
        }
        if (dtMs <= 0L) return
        var remaining = dtMs / 1000f
        val c = 2f * damping * sqrt(stiffness)
        while (remaining > 0f) {
            val h = if (remaining > SUBSTEP) SUBSTEP else remaining
            for (i in 0 until Pose.SIZE) {
                val a = -stiffness * (current.v[i] - target[i]) - c * velocity[i]
                velocity[i] += a * h
                current.v[i] += velocity[i] * h
            }
            remaining -= h
        }
    }

    private companion object {
        // Faster than the default spatial spring so a walk cycle keeps its cadence; still under-damped for follow-through.
        const val SPRING_DAMPING = MotionTokens.Spring.SPATIAL_DEFAULT_DAMPING
        const val SPRING_STIFFNESS = 900f
        const val SUBSTEP = 1f / 240f
        const val MAX_STEP_MS = 250L
    }
}

/** Joint positions in canvas space after solving a [Pose]; reused every frame. */
class FigureJoints {
    internal val p = FloatArray(22)

    val hipX get() = p[HIP]
    val hipY get() = p[HIP + 1]
    val neckX get() = p[NECK]
    val neckY get() = p[NECK + 1]
    val headX get() = p[HEAD]
    val headY get() = p[HEAD + 1]
    val frontHandX get() = p[F_HAND]
    val frontHandY get() = p[F_HAND + 1]
    val backHandX get() = p[B_HAND]
    val backHandY get() = p[B_HAND + 1]
    val frontFootX get() = p[F_FOOT]
    val backFootX get() = p[B_FOOT]
    val frontFootY get() = p[F_FOOT + 1]

    /** Direction of the front forearm, degrees from straight down, for props held in that hand. */
    var frontForearmAngle = 0f
        internal set
    var headRadius = 0f
        internal set

    internal companion object {
        const val HIP = 0
        const val NECK = 2
        const val HEAD = 4
        const val B_ELBOW = 6
        const val B_HAND = 8
        const val F_ELBOW = 10
        const val F_HAND = 12
        const val B_KNEE = 14
        const val B_FOOT = 16
        const val F_KNEE = 18
        const val F_FOOT = 20
    }
}

/** Skeleton proportions in figure heights, and the solver. Pure maths: no Compose types. */
object Skeleton {
    const val HEAD_R = 0.085f
    const val NECK = 0.045f
    const val TORSO = 0.29f
    const val UPPER = 0.15f
    const val FORE = 0.14f
    const val THIGH = 0.21f
    const val SHIN = 0.20f

    private fun rad(deg: Float) = deg * 0.017453292f

    /** Height of a standing figure from foot to top of head, in figure heights. */
    const val STAND = THIGH + SHIN + TORSO + NECK + 2 * HEAD_R

    fun solve(
        pose: Pose,
        x: Float,
        groundY: Float,
        h: Float,
        faceRight: Boolean,
        out: FigureJoints,
    ) {
        val s = if (faceRight) 1f else -1f
        val v = pose.v
        val dropF = THIGH * cos(rad(v[Pose.F_THIGH])) + SHIN * cos(rad(v[Pose.F_THIGH] - v[Pose.F_KNEE]))
        val dropB = THIGH * cos(rad(v[Pose.B_THIGH])) + SHIN * cos(rad(v[Pose.B_THIGH] - v[Pose.B_KNEE]))
        val hipX = x
        val hipY = groundY - max(dropF, dropB) * h - v[Pose.LIFT] * h
        val p = out.p
        p[FigureJoints.HIP] = hipX
        p[FigureJoints.HIP + 1] = hipY
        val lean = rad(v[Pose.LEAN])
        val nx = hipX + s * sin(lean) * TORSO * h
        val ny = hipY - cos(lean) * TORSO * h
        p[FigureJoints.NECK] = nx
        p[FigureJoints.NECK + 1] = ny
        val ha = rad(v[Pose.LEAN] + v[Pose.HEAD])
        val hd = (NECK + HEAD_R) * h
        p[FigureJoints.HEAD] = nx + s * sin(ha) * hd
        p[FigureJoints.HEAD + 1] = ny - cos(ha) * hd
        out.headRadius = HEAD_R * h
        // Shoulders sit just below the neck.
        val sx = hipX + s * sin(lean) * TORSO * 0.9f * h
        val sy = hipY - cos(lean) * TORSO * 0.9f * h
        limb(p, FigureJoints.B_ELBOW, FigureJoints.B_HAND, sx, sy, v[Pose.B_UP], v[Pose.B_FORE], UPPER * h, FORE * h, s, 1f)
        limb(p, FigureJoints.F_ELBOW, FigureJoints.F_HAND, sx, sy, v[Pose.F_UP], v[Pose.F_FORE], UPPER * h, FORE * h, s, 1f)
        limb(p, FigureJoints.B_KNEE, FigureJoints.B_FOOT, hipX, hipY, v[Pose.B_THIGH], v[Pose.B_KNEE], THIGH * h, SHIN * h, s, -1f)
        limb(p, FigureJoints.F_KNEE, FigureJoints.F_FOOT, hipX, hipY, v[Pose.F_THIGH], v[Pose.F_KNEE], THIGH * h, SHIN * h, s, -1f)
        out.frontForearmAngle = v[Pose.F_UP] + v[Pose.F_FORE]
    }

    private fun limb(
        p: FloatArray,
        mid: Int,
        end: Int,
        ox: Float,
        oy: Float,
        a1: Float,
        a2: Float,
        l1: Float,
        l2: Float,
        s: Float,
        sign: Float,
    ) {
        val r1 = rad(a1)
        val mx = ox + s * sin(r1) * l1
        val my = oy + cos(r1) * l1
        val r2 = rad(a1 + sign * a2)
        p[mid] = mx
        p[mid + 1] = my
        p[end] = mx + s * sin(r2) * l2
        p[end + 1] = my + cos(r2) * l2
    }
}
