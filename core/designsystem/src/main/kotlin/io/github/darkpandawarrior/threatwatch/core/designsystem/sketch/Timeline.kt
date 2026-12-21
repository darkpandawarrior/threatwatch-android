package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

/** How a key is reached from the one before it. */
enum class Ease { Smooth, Linear, Hold }

private fun ease(
    e: Ease,
    f: Float,
): Float =
    when (e) {
        Ease.Linear -> f
        Ease.Hold -> 0f
        Ease.Smooth -> f * f * (3f - 2f * f)
    }

private fun wrap(
    timeMs: Long,
    loopMs: Long,
): Long = if (loopMs > 0L) ((timeMs % loopMs) + loopMs) % loopMs else timeMs

class PoseKey(
    val atMs: Long,
    val pose: Pose,
    val ease: Ease = Ease.Smooth,
)

class FloatKey(
    val atMs: Long,
    val value: Float,
    val ease: Ease = Ease.Smooth,
)

/**
 * A looping keyframe track of poses. Keys must be ordered by time and the last key must not be after
 * [loopMs]; put the first pose again at [loopMs] for a seamless loop. Between two keys the pose is
 * interpolated with the later key's [Ease]; [PoseAnimator] then springs onto it for follow-through.
 */
class PoseTrack(
    val keys: List<PoseKey>,
    val loopMs: Long,
) {
    init {
        require(keys.isNotEmpty()) { "A track needs at least one key" }
        require(keys.zipWithNext().all { (a, b) -> a.atMs <= b.atMs }) { "Keys must be ordered by time" }
        require(loopMs <= 0L || keys.last().atMs <= loopMs) { "Last key is after the loop end" }
    }

    fun sampleInto(
        timeMs: Long,
        out: FloatArray,
    ) {
        val t = wrap(timeMs, loopMs)
        var i = 0
        while (i + 1 < keys.size && keys[i + 1].atMs <= t) i++
        val a = keys[i]
        if (i + 1 >= keys.size || t <= a.atMs) {
            a.pose.v.copyInto(out)
            return
        }
        val b = keys[i + 1]
        val f = ease(b.ease, (t - a.atMs).toFloat() / (b.atMs - a.atMs))
        Pose.lerpInto(a.pose.v, b.pose.v, f, out)
    }

    /** The pose at [timeMs], allocating; for tests and tooling. */
    fun poseAt(timeMs: Long): Pose = Pose(FloatArray(Pose.SIZE)).also { sampleInto(timeMs, it.v) }

    /** Reduced motion: the single static key pose, no interpolation. */
    fun keyPose(
        keyMs: Long,
        reduced: Boolean,
        timeMs: Long,
    ): Pose = poseAt(if (reduced) keyMs else timeMs)
}

/** A looping keyframe track of one number (x position, swing angle, a 0..1 progress). */
class FloatTrack(
    val keys: List<FloatKey>,
    val loopMs: Long,
) {
    init {
        require(keys.isNotEmpty()) { "A track needs at least one key" }
        require(keys.zipWithNext().all { (a, b) -> a.atMs <= b.atMs }) { "Keys must be ordered by time" }
        require(loopMs <= 0L || keys.last().atMs <= loopMs) { "Last key is after the loop end" }
    }

    fun sample(timeMs: Long): Float {
        val t = wrap(timeMs, loopMs)
        var i = 0
        while (i + 1 < keys.size && keys[i + 1].atMs <= t) i++
        val a = keys[i]
        if (i + 1 >= keys.size || t <= a.atMs) return a.value
        val b = keys[i + 1]
        val f = ease(b.ease, (t - a.atMs).toFloat() / (b.atMs - a.atMs))
        return a.value + (b.value - a.value) * f
    }
}

class PoseTrackBuilder {
    internal val keys = ArrayList<PoseKey>()

    fun at(
        ms: Long,
        pose: Pose,
        ease: Ease = Ease.Smooth,
    ) {
        keys += PoseKey(ms, pose, ease)
    }

    /** Emits a clip cycling over [durationMs] from [startMs]: one key per clip pose per period, ending exactly at the end time. */
    fun clip(
        startMs: Long,
        durationMs: Long,
        clip: PoseClip,
        ease: Ease = Ease.Smooth,
    ) {
        val step = clip.periodMs / clip.keys.size
        var k = 0
        while (k * step < durationMs) {
            at(startMs + k * step, clip.keys[k % clip.keys.size], ease)
            k++
        }
        at(startMs + durationMs, clip.keys[k % clip.keys.size], ease)
    }
}

class FloatTrackBuilder {
    internal val keys = ArrayList<FloatKey>()

    fun at(
        ms: Long,
        value: Float,
        ease: Ease = Ease.Smooth,
    ) {
        keys += FloatKey(ms, value, ease)
    }
}

fun poseTrack(
    loopMs: Long,
    build: PoseTrackBuilder.() -> Unit,
): PoseTrack = PoseTrack(PoseTrackBuilder().apply(build).keys.toList(), loopMs)

fun floatTrack(
    loopMs: Long,
    build: FloatTrackBuilder.() -> Unit,
): FloatTrack = FloatTrack(FloatTrackBuilder().apply(build).keys.toList(), loopMs)
