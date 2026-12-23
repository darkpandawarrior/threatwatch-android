package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToLong

/** The dial's centre and radius on its canvas, in pixels. */
data class DialRing(
    val x: Float,
    val y: Float,
    val radius: Float,
)

private const val SPREAD_STEPS = 11
private const val INNER = 0.56f

/**
 * Touching the watch dial, in plain numbers. A "turn" is a share of the face, clockwise, with 0 (midnight) at the
 * top, the same as [DialMath.dayFraction].
 */
object DialTouch {
    /** Where the ring is on a canvas of [width] by [height], with [over] kept free above and beside it and [under] below. */
    fun ring(
        width: Float,
        height: Float,
        over: Float,
        under: Float,
    ): DialRing {
        val radius = minOf(width / 2f - over, (height - over - under) / 2f)
        return DialRing(width / 2f, over + radius, radius)
    }

    /** How far out a dot sits, as a share of the radius. [seed] spreads the dots so close hours do not stack. */
    fun dotShare(seed: Int): Float = 0.65f + 0.22f * ((seed * 7).mod(SPREAD_STEPS) / 10f)

    /** The turn the point ([x], [y]) is at, seen from the centre of [ring]. */
    fun turnAt(
        ring: DialRing,
        x: Float,
        y: Float,
    ): Float = wrap((atan2(x - ring.x, ring.y - y) / (2 * PI)).toFloat())

    /**
     * Whether a touch there is on the ring: from the inner circle to [reach] outside the rim, and never a band
     * narrower than two [reach]es.
     */
    fun onRing(
        ring: DialRing,
        x: Float,
        y: Float,
        reach: Float,
    ): Boolean {
        val out = hypot(x - ring.x, y - ring.y)
        return out >= minOf(ring.radius * INNER, ring.radius - reach) && out <= ring.radius + reach
    }

    /**
     * Whether a movement of ([dx], [dy]) from ([x], [y]) goes round the ring more than across it. A swipe straight up
     * from the top of the ring goes across it, so it is left to whatever scrolls.
     */
    fun goesRound(
        ring: DialRing,
        x: Float,
        y: Float,
        dx: Float,
        dy: Float,
    ): Boolean {
        val rx = x - ring.x
        val ry = y - ring.y
        return abs(dy * rx - dx * ry) > abs(dx * rx + dy * ry)
    }

    /** The shortest way from [from] to [to], in turns from -0.5 to 0.5; clockwise is positive. */
    fun shortest(
        from: Float,
        to: Float,
    ): Float = wrap(to - from + 0.5f) - 0.5f

    /** The index in [turns] closest to [turn] round the face, so 23:50 is close to 00:10. Null with none. */
    fun nearest(
        turn: Float,
        turns: List<Float>,
    ): Int? = turns.indices.minByOrNull { abs(shortest(turn, turns[it])) }

    /** Whether a hand going the short way from [from] to [to] went past [mark], or stopped on it. */
    fun passed(
        from: Float,
        to: Float,
        mark: Float,
    ): Boolean {
        val moved = shortest(from, to)
        val there = shortest(from, mark)
        return if (moved > 0) there > 0 && there <= moved else there < 0 && there >= moved
    }

    /**
     * The latest moment, not after [now], at which the wall clock of [zone] read what [turn] shows. An hour the clocks
     * skipped reads as the hour after it, and an hour that came twice gives the later one that has happened.
     */
    fun momentAt(
        turn: Float,
        now: Instant,
        zone: ZoneId,
    ): Instant {
        val time = LocalTime.ofSecondOfDay((wrap(turn) * SECONDS_PER_DAY).roundToLong().mod(SECONDS_PER_DAY.toLong()))
        val today = now.atZone(zone).toLocalDate()
        return listOf(today, today.minusDays(1))
            .flatMap { day -> day.atTime(time).atZone(zone).let { listOf(it.withLaterOffsetAtOverlap(), it.withEarlierOffsetAtOverlap()) } }
            .map { it.toInstant() }
            .first { !it.isAfter(now) }
    }

    /**
     * The story [by] steps on in time from [from] among [byTime] (oldest first), going round at the ends. From no story
     * a step back gives the newest and a step on gives the oldest, as the face does from the hand at now.
     */
    fun step(
        byTime: List<String>,
        from: String?,
        by: Int,
    ): String? {
        if (byTime.isEmpty()) return null
        val at = byTime.indexOf(from)
        val start = if (at >= 0) at else if (by < 0) byTime.size else -1
        return byTime[(start + by).mod(byTime.size)]
    }

    private fun wrap(turn: Float): Float = (turn - floor(turn)).let { if (it >= 1f) 0f else it }
}

private const val SECONDS_PER_DAY = 86_400
