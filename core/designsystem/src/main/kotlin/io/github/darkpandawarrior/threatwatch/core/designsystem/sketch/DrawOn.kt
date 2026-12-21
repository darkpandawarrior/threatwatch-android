package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import kotlin.math.min

/** A sketch split into its pencil strokes (one path per contour) with measured lengths, built once and cached. */
class ContourSet(
    val paths: List<Path>,
    val lengths: FloatArray,
    val total: Float,
)

internal fun RoughOps.toContourSet(): ContourSet {
    val paths = ArrayList<Path>()
    var current: Path? = null
    var d = 0
    for (i in 0 until typeCount) {
        when (types[i]) {
            RoughOps.MOVE -> {
                current = Path().also { paths += it }
                current.moveTo(data[d], data[d + 1])
                d += 2
            }
            RoughOps.LINE -> {
                current?.lineTo(data[d], data[d + 1])
                d += 2
            }
            else -> {
                current?.cubicTo(data[d], data[d + 1], data[d + 2], data[d + 3], data[d + 4], data[d + 5])
                d += 6
            }
        }
    }
    val measure = PathMeasure()
    val lengths = FloatArray(paths.size)
    var total = 0f
    for (i in paths.indices) {
        measure.setPath(paths[i], false)
        lengths[i] = measure.length
        total += lengths[i]
    }
    return ContourSet(paths, lengths, total)
}

/**
 * Pencil-stroke reveal: trims a [ContourSet] to [0, fraction] of its total length, stroke by stroke (the
 * first pass of a line finishes before its overdrawn second pass begins). Owns its scratch path and
 * measure, so a reveal allocates nothing per frame.
 */
class DrawOnPath {
    private val measure = PathMeasure()
    private val scratch = Path()

    /** The returned path is reused on the next call: draw it before trimming again. */
    fun trim(
        set: ContourSet,
        fraction: Float,
    ): Path {
        scratch.rewind()
        if (fraction <= 0f) return scratch
        var remaining = set.total * fraction.coerceAtMost(1f)
        for (i in set.paths.indices) {
            if (remaining <= 0f) break
            val len = set.lengths[i]
            if (remaining >= len) {
                scratch.addPath(set.paths[i])
            } else {
                measure.setPath(set.paths[i], false)
                measure.getSegment(0f, min(remaining, len), scratch, true)
            }
            remaining -= len
        }
        return scratch
    }
}

/** Eased 0..1 progress of a reveal that starts at [startMs] and lasts [durationMs], for time [timeMs]. */
fun drawOnFraction(
    timeMs: Long,
    startMs: Long,
    durationMs: Long,
): Float {
    if (durationMs <= 0L) return if (timeMs >= startMs) 1f else 0f
    val t = ((timeMs - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
