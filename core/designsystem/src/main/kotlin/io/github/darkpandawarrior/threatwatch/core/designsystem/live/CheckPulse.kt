package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import java.time.Instant

private const val BEAT_MS = 1_200L

/** One beat for each new value: each check that answered. The value already there when watching starts is not news. */
class Beats {
    private var started = false
    private var last: Long? = null
    private var since: Long? = null

    fun see(
        value: Long?,
        atMs: Long,
    ) {
        if (!started) {
            started = true
        } else if (value != last && value != null) {
            since = atMs
        }
        last = value
    }

    /** How far the current beat has got, 0 to 1, or null between beats. */
    fun progress(atMs: Long): Float? = since?.let { (atMs - it) / BEAT_MS.toFloat() }?.takeIf { it >= 0f && it < 1f }
}

/** A flat trace that one pulse runs along each time [lastCheck] moves on. Decorative: the time beside it says it. */
@Composable
fun CheckPulse(
    lastCheck: Instant?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    var onScreen by remember { mutableStateOf(true) }
    val clock = rememberMotionClock(onScreen)
    val beats = remember { Beats() }
    val path = remember { Path() }
    SideEffect { beats.see(lastCheck?.toEpochMilli(), Snapshot.withoutReadObservation { clock.playMs }) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }
            .clearAndSetSemantics { },
    ) {
        clock.frame
        val mid = size.height / 2f
        val beat = beats.progress(clock.playMs).takeUnless { clock.still }
        path.reset()
        path.moveTo(0f, mid)
        if (beat != null) {
            val step = 8.dp.toPx()
            val at = beat * (size.width - step * 3f)
            path.lineTo(at, mid)
            path.lineTo(at + step, mid - size.height * 0.45f)
            path.lineTo(at + step * 2f, mid + size.height * 0.3f)
            path.lineTo(at + step * 3f, mid)
        }
        path.lineTo(size.width, mid)
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
