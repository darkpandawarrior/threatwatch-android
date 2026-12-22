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
import androidx.compose.ui.graphics.drawscope.rotate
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
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.FigureJoints
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Hat
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Pose
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Poses
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.RoughPen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawLantern
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawStickFigure
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.poseTrack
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
private const val LAP_MS = 60_000L
private const val PING_MS = 2_400L
private const val WALK_MS = 760L
private const val HOURS = 24

private val walk = poseTrack(WALK_MS) { clip(0, WALK_MS, Poses.Walk) }

/** Which dots are new to the dial, and when each started to ping. */
private class Pings {
    private var newest: Instant? = null
    val started = HashMap<String, Long>()

    fun see(
        dots: List<DialDot>,
        atMs: Long,
    ) {
        DialMath.arrivals(newest, dots.map { it.key to it.at }).forEach { started[it] = atMs }
        val latest = dots.maxOfOrNull { it.at } ?: return
        if (newest?.isAfter(latest) != true) newest = latest
    }
}

/**
 * The watch: 24 hours round, midnight at the top, a dot for each story of the last day at the hour it came out, a
 * sweep, the time, a mark at the next alert and the guard walking the rim. Everything that depends on time is read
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
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = accent)
    val dayWatch = stringResource(R.string.ds_day_watch)
    val nightWatch = stringResource(R.string.ds_night_watch)
    val time = remember(zone) { DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withZone(zone) }
    val measurer = rememberTextMeasurer()
    val pen = remember { RoughPen() }
    val joints = remember { FigureJoints() }
    val pose = remember { Pose(FloatArray(Pose.SIZE)) }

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
        val guard = 22.dp.toPx()
        val radius = size.minDimension / 2f - guard - 2.dp.toPx()
        if (radius <= 0f) return@Canvas
        val hand = DialMath.degrees(DialMath.dayFraction(moment, zone))

        val beam = if (still) null else (play % TURN_MS) * 360f / TURN_MS - 90f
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

        dots.forEachIndexed { i, dot ->
            if (!DialMath.onFace(dot.at, moment)) return@forEachIndexed
            val angle = DialMath.degrees(DialMath.dayFraction(dot.at, zone))
            val at = on(angle, radius * (0.65f + 0.22f * ((i * 7 % 11) / 10f)))
            val lit = beam?.let { (1f - ((it - angle + 720f) % 360f) / 90f).coerceAtLeast(0f) } ?: 0f
            drawCircle(dot.color.copy(alpha = 0.7f + 0.3f * lit), (3.dp.toPx()) * (1f + 0.7f * lit), at)
            val age = pings.started[dot.key]?.let { play - it }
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

        // Standing still he waits at the present hour; moving he walks a lap a minute.
        val station = if (still) hand else (play % LAP_MS) * 360f / LAP_MS - 90f
        if (still) Poses.Idle.v.copyInto(pose.v) else walk.sampleInto(play, pose.v)
        pen.color = ink
        pen.roughness = 0.4f
        pen.strokeWidth = 1.4.dp.toPx()
        val foot = on(station, radius + 1.dp.toPx())
        translate(foot.x, foot.y) {
            rotate(station + 90f, Offset.Zero) {
                drawStickFigure(pen, pose, joints, 0f, 0f, guard, hat = Hat.Cap)
                val flicker = if (still) 0.5f else 0.5f + 0.5f * sin(play / 130f)
                drawLantern(pen, guard * 0.36f, -guard * 0.34f, guard * 0.3f, flicker, alert)
            }
        }
    }
}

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
