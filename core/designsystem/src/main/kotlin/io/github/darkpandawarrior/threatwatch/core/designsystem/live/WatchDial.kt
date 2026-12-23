package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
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
    /** Named in the middle while the hand is on the dot. */
    val title: String = "",
)

private const val TURN_MS = 8_000L
private const val PING_MS = 2_400L
/** An arriving dot is in place after this share of its ping, as an arriving row is after this share of its glow. */
private const val LAND_MS = PING_MS / 4
private const val INNER = 0.56f
/** While a story is named the middle grows to this share of the radius, just short of the dots. */
private const val READOUT = 0.61f
private const val TITLE_WIDTH = 0.86f
private const val TITLE_LINES = 3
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
 *
 * With [onPick] and a dot to pick, the dial has a hand at now that can be dragged round the ring, and a tap on a dot
 * or the keys or screen reader actions pick a story too. See [DialHand].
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
    onPick: ((String) -> Unit)? = null,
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
    val shortTime = remember(zone) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone) }
    // With the weekday: the face holds a day of stories, so 4:00 PM may be yesterday's.
    val weekday = remember(zone) { DateTimeFormatter.ofPattern("EEE").withZone(zone) }
    val titleStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface, textAlign = TextAlign.Center)
    val scope = rememberCoroutineScope()
    val hand = remember { DialHand(scope) }.takeIf { onPick != null && dots.isNotEmpty() }
    if (hand != null) {
        val haptics = LocalHapticFeedback.current
        val spring = motionSpatialSpring<Float>()
        SideEffect {
            hand.now = now
            hand.zone = zone
            hand.haptics = haptics
            hand.spring = spring
            hand.onPick = onPick ?: {}
            hand.dots = dots
        }
    }
    val chosen = hand?.story?.let { key -> dots.firstOrNull { it.key == key } }
    // When the named story was published, never where the hand is. The middle and the screen reader share it.
    val published = chosen?.let { "${weekday.format(it.at)} ${shortTime.format(it.at)}" }
    val spoken = chosen?.let { stringResource(R.string.ds_dial_story, it.title, published.orEmpty()) }
    val previous = stringResource(R.string.ds_dial_previous)
    val next = stringResource(R.string.ds_dial_next)
    val go = stringResource(R.string.ds_dial_go)
    val back = stringResource(R.string.ds_dial_back)

    Canvas(
        modifier
            .onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }
            .testTag("watch-dial")
            .then(if (hand != null) Modifier.dialHand(hand) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                if (hand != null) {
                    spoken?.let { stateDescription = it }
                    customActions =
                        listOfNotNull(
                            CustomAccessibilityAction(previous) { hand.step(-1) },
                            CustomAccessibilityAction(next) { hand.step(1) },
                            spoken?.let { CustomAccessibilityAction(go) { hand.go() } },
                            spoken?.let { CustomAccessibilityAction(back) { hand.rest() } },
                        )
                }
            },
    ) {
        clock.frame
        val moment = now()
        val play = clock.playMs
        val still = clock.still
        val tall = GUARD_HEIGHT.toPx()
        val ring = watchDialRing(size.width, size.height)
        val radius = ring.radius
        if (radius <= 0f) return@Canvas
        translate(top = ring.y - size.height / 2f) {
            val nowTurn = DialMath.dayFraction(moment, zone)

            val beam = if (still || offline) null else (play % TURN_MS) * 360f / TURN_MS - 90f
            if (beam != null) sweep(beam, radius, accent, inner = radius * INNER)
            listOf(INNER, 0.78f).forEach { drawCircle(colors.outlineVariant, radius * it, style = Stroke(1.dp.toPx())) }
            drawCircle(colors.surfaceContainerHighest, radius, style = Stroke(3.dp.toPx()))
            // The part of today already watched.
            drawArc(accent, -90f, nowTurn * 360f, false, center - Offset(radius, radius), Size(radius * 2f, radius * 2f), style = Stroke(3.dp.toPx()))
            repeat(HOURS) { hour ->
                val angle = DialMath.degrees(hour / HOURS.toFloat())
                val long = if (hour % 6 == 0) 8.dp.toPx() else 4.dp.toPx()
                drawLine(colors.outline, on(angle, radius - 2.dp.toPx()), on(angle, radius - 2.dp.toPx() - long), 1.dp.toPx())
            }

            if (hand?.focused == true) drawCircle(accent, radius + 6.dp.toPx(), style = Stroke(2.dp.toPx()))

            // The newest arrival the lantern is still up for.
            var lifted: Offset? = null
            var liftedFor = Long.MAX_VALUE
            var picked: Offset? = null
            dots.forEachIndexed { i, dot ->
                if (!DialMath.onFace(dot.at, moment)) return@forEachIndexed
                val angle = DialMath.degrees(DialMath.dayFraction(dot.at, zone))
                val age = pings.started[dot.key]?.let { play - it }
                // A new story comes in from the rim.
                val landed = if (hand == null || age == null || still) 1f else (age / LAND_MS.toFloat()).coerceAtMost(1f)
                // Dots that can be picked keep their place when another lands.
                val share = DialTouch.dotShare(if (hand == null) i else dot.key.hashCode())
                val at = on(angle, radius * (1f - (1f - share) * landed))
                val lit = beam?.let { (1f - ((it - angle + 720f) % 360f) / 90f).coerceAtLeast(0f) } ?: 0f
                val big = if (dot.key == chosen?.key) 1f else lit
                if (dot.key == chosen?.key) picked = at
                drawCircle(dot.color.copy(alpha = (0.75f + 0.25f * big) * landed), 3.5.dp.toPx() * (1f + 0.6f * big), at)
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

            val middle = radius * if (chosen == null) INNER else READOUT
            if (chosen != null) drawCircle(colors.surfaceContainer, middle)
            picked?.let { drawCircle(colors.onSurface, 8.dp.toPx(), it, style = Stroke(1.5.dp.toPx())) }
            if (hand != null) {
                val turn = hand.turn(nowTurn)
                val angle = DialMath.degrees(turn)
                val tip = on(angle, radius)
                drawLine(accent, on(angle, middle), tip, 2.dp.toPx(), StrokeCap.Round)
                drawCircle(accent, (if (chosen != null) 7.dp else 5.dp).toPx(), tip)
                // One pulse from the hand as a new story lands.
                if (liftedFor < LAND_MS && !still) {
                    val t = liftedFor / LAND_MS.toFloat()
                    drawCircle(accent.copy(alpha = 1f - t), 5.dp.toPx() + 10.dp.toPx() * t, tip, style = Stroke(2.dp.toPx()))
                }
            }

            val inside = middle * 2f - (if (chosen == null) 8.dp else 2.dp).toPx()
            if (hand != null && chosen != null) {
                // Wider with large text, then shrunk to fit, so words are not broken in half.
                val width = (inside * TITLE_WIDTH * sqrt(fontScale.coerceAtLeast(1f))).toInt()
                val title =
                    measurer.measure(
                        chosen.title,
                        titleStyle,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = TITLE_LINES,
                        constraints = Constraints(minWidth = width, maxWidth = width),
                    )
                centred(measurer.measure(published.orEmpty(), labelStyle, softWrap = false, maxLines = 1), title, inside)
            } else {
                val clockLine = measurer.measure(time.format(moment), timeStyle, softWrap = false, maxLines = 1)
                val watchLine = measurer.measure(if (DialMath.isNight(moment, zone)) nightWatch else dayWatch, labelStyle, softWrap = false, maxLines = 1)
                centred(clockLine, watchLine, inside)
            }
        }
    }
}

private val GUARD_HEIGHT = 45.dp

/** Under the ring: the next alert's mark sits there when it falls in the lower half of the day. */
private val UNDER = 14.dp

/** The ring of a [WatchDial] on a canvas this size: room for the guard above and beside it, and for a mark under it. */
fun Density.watchDialRing(
    width: Float,
    height: Float,
): DialRing = DialTouch.ring(width, height, over = GUARD_HEIGHT.toPx() + 2.dp.toPx(), under = UNDER.toPx())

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
