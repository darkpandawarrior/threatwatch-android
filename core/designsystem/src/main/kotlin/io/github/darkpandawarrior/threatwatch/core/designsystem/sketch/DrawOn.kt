package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import kotlin.math.min

/**
 * Pencil-stroke reveal: trims a multi-contour sketch path to [0, fraction] of its total length, contour
 * by contour (first stroke finishes before the overdrawn second one begins). Owns its scratch path and
 * measure, so a reveal allocates nothing per frame.
 */
class DrawOnPath {
    private val measure = PathMeasure()
    private val scratch = Path()

    /** The returned path is reused on the next call: draw it before trimming again. */
    fun trim(
        src: Path,
        fraction: Float,
    ): Path {
        if (fraction >= 1f) return src
        scratch.rewind()
        if (fraction <= 0f) return scratch
        measure.setPath(src, false)
        var total = 0f
        do {
            total += measure.length
        } while (measure.nextContour())
        var remaining = total * fraction
        measure.setPath(src, false)
        do {
            if (remaining <= 0f) break
            val take = min(measure.length, remaining)
            measure.getSegment(0f, take, scratch, true)
            remaining -= take
        } while (measure.nextContour())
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
