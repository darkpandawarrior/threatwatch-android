package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private const val GROW_MS = 900L

/** Goes from the value shown before to [target] on the motion clock. Holds no composition state: read it while drawing. */
private class Travel(start: Float) {
    var from = start
    var to = start
    var since = 0L

    fun aim(
        target: Float,
        atMs: Long,
    ) {
        if (target == to) return
        from = at(atMs)
        to = target
        since = atMs
    }

    fun progress(atMs: Long) = FastOutSlowInEasing.transform(((atMs - since) / GROW_MS.toFloat()).coerceIn(0f, 1f))

    fun at(atMs: Long) = from + (to - from) * progress(atMs)
}

/** A value that travels from where it was to [target]; from [start] the first time. With nothing moving it is [target]. */
@Composable
private fun rememberTravel(
    target: Float,
    start: Float,
    clock: MotionClock,
): () -> Float {
    val travel = remember { Travel(start).apply { since = Snapshot.withoutReadObservation { clock.playMs } } }
    travel.aim(target, Snapshot.withoutReadObservation { clock.playMs })
    return {
        clock.frame
        if (clock.still) target else travel.at(clock.playMs)
    }
}

/** A plain bar [fraction] of its width long, growing to it from where it was. Decorative: the number is beside it. */
@Composable
fun GrowBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 8.dp,
    clock: MotionClock = rememberMotionClock(),
) {
    val shown = rememberTravel(fraction.coerceIn(0f, 1f), start = 0f, clock)
    Spacer(modifier.fillMaxWidth().height(height).drawBehind { bar(shown(), color, track) })
}

/** A bar that shows [fraction] as it is now, for a wait that drains. */
@Composable
fun DrainBar(
    fraction: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 6.dp,
    clock: MotionClock = rememberMotionClock(),
) {
    Spacer(
        modifier.fillMaxWidth().height(height).drawBehind {
            clock.frame
            bar(fraction().coerceIn(0f, 1f), color, track)
        },
    )
}

/**
 * A row of upright bars over their tracks, one per value, the first at the start edge. Each grows to its share
 * of the height as [GrowBar] does. Decorative: the caller says the values in words.
 */
@Composable
fun ColumnBars(
    fractions: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 56.dp,
    gap: Dp = 4.dp,
    clock: MotionClock = rememberMotionClock(),
) {
    val shown = fractions.mapIndexed { index, fraction -> key(index) { rememberTravel(fraction.coerceIn(0f, 1f), start = 0f, clock) } }
    Spacer(
        modifier.fillMaxWidth().height(height).drawBehind {
            if (shown.isEmpty()) return@drawBehind
            val space = gap.toPx()
            val width = (size.width - space * (shown.size - 1)) / shown.size
            val round = CornerRadius(width / 4f)
            shown.forEachIndexed { index, value ->
                val at = index * (width + space)
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - at - width else at
                drawRoundRect(track, Offset(left, 0f), Size(width, size.height), round)
                val tall = size.height * value()
                if (tall > 0f) drawRoundRect(color, Offset(left, size.height - tall), Size(width, tall), round)
            }
        },
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.bar(
    fraction: Float,
    color: Color,
    track: Color,
) {
    val round = CornerRadius(size.height / 2f)
    drawRoundRect(track, cornerRadius = round)
    val width = size.width * fraction
    if (width <= 0f) return
    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    drawRoundRect(color, Offset(left, 0f), Size(width, size.height), round)
}
