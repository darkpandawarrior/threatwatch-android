package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LocalSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One story on the dial, at the hour it was published. */
@Immutable
data class DialDot(
    val key: String,
    val at: Instant,
    val color: Color,
)

private const val TURN_MS = 8_000L
private const val PING_MS = 2_400L
private const val HOURS = 24

/** Which dots are new to the dial, and when each started to ping. */
private class Pings {
    private val arrivals = Arrivals()
    val started = HashMap<String, Long>()

    fun see(
        dots: List<DialDot>,
        atMs: Long,
    ) {
        arrivals.next(dots.map { it.key to it.at }).forEach { started.getOrPut(it) { atMs } }
    }
}

/**
 * The watch: 24 hours round, midnight at the top, a dot for each story of the last day at the hour it came out, a
 * sweep, the time, a mark at the next alert and the guard walking the top of the rim. A new story pings its dot and he lifts his
 * lantern to it. While [offline] there is no sweep and he stands still with the lantern dimmed. Everything that depends on time is read
 * while drawing. TalkBack hears [description] and nothing that ticks.
 */
@Composable
fun WatchDial(
    dots: List<DialDot>,
    now: () -> Instant,
    zone: ZoneId,
    description: String,
    modifier: Modifier = Modifier,
    nextAlertAt: Instant? = null,
    offline: Boolean = false,
) {
    var onScreen by remember { mutableStateOf(true) }
    val clock = rememberMotionClock(onScreen)
    val pings = remember { Pings() }
    SideEffect { pings.see(dots, Snapshot.withoutReadObservation { clock.playMs }) }

    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val alert = LocalSemanticColors.current.warning
    val ink = colors.onSurface.copy(alpha = 0.85f)
    val timeStyle = MaterialTheme.typography.titleLarge.copy(color = colors.onSurface)
    val labelStyle = MaterialTheme.typography.labelLarge.copy(color = accent)
    val dayWatch = stringResource(R.string.ds_day_watch)
    val nightWatch = stringResource(R.string.ds_night_watch)
    val time = remember(zone) { DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withZone(zone) }
    val measurer = rememberTextMeasurer()
    val guard = remember { WatchGuard() }

    Canvas(
        modifier
            .onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }
            .testTag("watch-dial")
            .clearAndSetSemantics { contentDescription = description },
    ) {
        clock.frame
        val moment = now()
        val play = clock.playMs
        val still = clock.still
        val tall = GUARD_HEIGHT.toPx()
        // Room for the guard above and on both sides, and only for the next alert's mark underneath.
        val over = tall + 2.dp.toPx()
        val radius = minOf(size.width / 2f - over, (size.height - over - UNDER.toPx()) / 2f)
        if (radius <= 0f) return@Canvas
        translate(top = over + radius - size.height / 2f) {
            val hand = DialMath.degrees(DialMath.dayFraction(moment, zone))

            val beam = if (still || offline) null else (play % TURN_MS) * 360f / TURN_MS - 90f
            if (beam != null) sweep(beam, radius, accent, inner = radius * 0.56f)
            listOf(0.56f, 0.78f).forEach { drawCircle(colors.outlineVariant, radius * it, style = Stroke(1.dp.toPx())) }
            drawCircle(colors.surfaceContainerHighest, radius, style = Stroke(3.dp.toPx()))
            // The part of today already watched.
            drawArc(accent, -90f, hand + 90f, false, center - Offset(radius, radius), Size(radius * 2f, radius * 2f), style = Stroke(3.dp.toPx()))
            repeat(HOURS) { hour ->
                val angle = DialMath.degrees(hour / HOURS.toFloat())
                val long = if (hour % 6 == 0) 8.dp.toPx() else 4.dp.toPx()
                drawLine(colors.outline, on(angle, radius - 2.dp.toPx()), on(angle, radius - 2.dp.toPx() - long), 1.dp.toPx())
            }

            // The newest arrival the lantern is still up for.
            var lifted: Offset? = null
            var liftedFor = Long.MAX_VALUE
            dots.forEachIndexed { i, dot ->
                if (!DialMath.onFace(dot.at, moment)) return@forEachIndexed
                val angle = DialMath.degrees(DialMath.dayFraction(dot.at, zone))
                val at = on(angle, radius * (0.65f + 0.22f * ((i * 7 % 11) / 10f)))
                val lit = beam?.let { (1f - ((it - angle + 720f) % 360f) / 90f).coerceAtLeast(0f) } ?: 0f
                drawCircle(dot.color.copy(alpha = 0.75f + 0.25f * lit), 3.5.dp.toPx() * (1f + 0.6f * lit), at)
                val age = pings.started[dot.key]?.let { play - it }
                if (age != null && age < liftedFor && lanternLift(age) > 0f) {
                    lifted = at
                    liftedFor = age
                }
                if (age != null && age < PING_MS && !still) {
                    val t = age / PING_MS.toFloat()
                    drawCircle(dot.color.copy(alpha = 1f - t), 3.dp.toPx() + 30.dp.toPx() * t, at, style = Stroke(2.dp.toPx()))
                }
            }

            if (nextAlertAt != null && DialMath.markable(nextAlertAt, moment)) {
                val at = on(DialMath.degrees(DialMath.dayFraction(nextAlertAt, zone)), radius + 8.dp.toPx())
                val beat = if (still) 0f else sin(play / 320f) * 1.dp.toPx()
                drawCircle(alert, 4.dp.toPx() + beat, at)
            }

            val inside = radius * 0.56f * 2f - 8.dp.toPx()
            val clockLine = measurer.measure(time.format(moment), timeStyle, softWrap = false, maxLines = 1)
            val watchLine = measurer.measure(if (DialMath.isNight(moment, zone)) nightWatch else dayWatch, labelStyle, softWrap = false, maxLines = 1)
            centred(clockLine, watchLine, inside)

            val standing = still || offline
            val stance =
                WatchGuard.Stance(
                    station = guardStation(play, standing),
                    stepMs = if (still) 0L else play,
                    offline = offline,
                    towards = lifted.takeUnless { standing },
                    faceRight = standing || guardWalksRight(play),
                    lift = if (lifted == null || standing) 0f else lanternLift(liftedFor),
                    flicker = if (still) 0.5f else 0.5f + 0.5f * sin(play / 130f),
                )
            with(guard) { draw(stance, radius, tall, ink, alert) }
        }
    }
}

private val GUARD_HEIGHT = 45.dp

/** Under the ring: the next alert's mark sits there when it falls in the lower half of the day. */
private val UNDER = 14.dp

private fun DrawScope.on(
    degrees: Float,
    out: Float,
): Offset = center + Offset(cos(degrees.toRadians()) * out, sin(degrees.toRadians()) * out)

/** The time over the name of the watch, in the middle, both shrunk together when large text would not fit. */
private fun DrawScope.centred(
    top: TextLayoutResult,
    bottom: TextLayoutResult,
    room: Float,
) {
    val width = maxOf(top.size.width, bottom.size.width).toFloat()
    val height = (top.size.height + bottom.size.height).toFloat()
    val fit = minOf(1f, room / sqrt(width * width + height * height))
    translate(center.x, center.y) {
        scale(fit, Offset.Zero) {
            drawText(top, topLeft = Offset(-top.size.width / 2f, -height / 2f))
            drawText(bottom, topLeft = Offset(-bottom.size.width / 2f, -height / 2f + top.size.height))
        }
    }
}
