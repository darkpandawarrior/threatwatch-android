package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private const val SECONDS_PER_DAY = 86_400L
private const val SECONDS_PER_HOUR = 3_600L
private const val SECONDS_PER_MINUTE = 60L
private const val MILLIS_PER_SECOND = 1_000L
private const val NIGHT_FROM = 19
private const val NIGHT_UNTIL = 6
private val DAY = Duration.ofHours(24)

/** Where things sit on the 24 hour watch dial. Positions follow the wall clock, so a clock change moves them with it. */
object DialMath {
    /** The share of a turn the wall clock of [zone] shows at [at]; 0 is midnight. */
    fun dayFraction(
        at: Instant,
        zone: ZoneId,
    ): Float = at.atZone(zone).toLocalTime().toSecondOfDay() / SECONDS_PER_DAY.toFloat()

    /** [fraction] of a turn as canvas degrees, with midnight at the top. */
    fun degrees(fraction: Float): Float = fraction * 360f - 90f

    fun isNight(
        at: Instant,
        zone: ZoneId,
    ): Boolean {
        val hour = at.atZone(zone).hour
        return hour >= NIGHT_FROM || hour < NIGHT_UNTIL
    }

    /** A story is on the face for the 24 hours after it was published, so no two days share an hour. */
    fun onFace(
        at: Instant,
        now: Instant,
    ): Boolean = !at.isAfter(now) && Duration.between(at, now) < DAY

    /** A coming alert is marked only when its hour is the next one of that name. */
    fun markable(
        next: Instant,
        now: Instant,
    ): Boolean = next.isAfter(now) && Duration.between(now, next) <= DAY

    /** Keys of the stories newer than [newestSeen], the newest time shown before. None on the first showing. */
    fun arrivals(
        newestSeen: Instant?,
        stories: List<Pair<String, Instant>>,
    ): Set<String> =
        if (newestSeen == null) emptySet() else stories.filter { it.second.isAfter(newestSeen) }.mapTo(HashSet()) { it.first }
}

/** What is left until a moment, in whole seconds rounded up, so zero shows only once it is reached. */
data class TimeLeft(
    val days: Long,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
) {
    /** "05:09:00"; the days are worded by the caller. */
    fun clock(): String = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)

    companion object {
        fun until(
            now: Instant,
            target: Instant,
        ): TimeLeft {
            val millis = Duration.between(now, target).toMillis().coerceAtLeast(0)
            val total = (millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
            return TimeLeft(
                days = total / SECONDS_PER_DAY,
                hours = (total % SECONDS_PER_DAY / SECONDS_PER_HOUR).toInt(),
                minutes = (total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toInt(),
                seconds = (total % SECONDS_PER_MINUTE).toInt(),
            )
        }
    }
}

/** The fire before [next] on the same cadence, on the wall clock of [zone]; null when it fires as things happen. */
fun previousFire(
    next: Instant,
    cadence: Cadence,
    zone: ZoneId,
): Instant? {
    val at = next.atZone(zone)
    return when (cadence) {
        Cadence.Realtime -> null
        is Cadence.Hourly -> at.minusHours(1)
        is Cadence.Daily -> at.minusDays(1)
        is Cadence.Weekly -> at.minusWeeks(1)
        is Cadence.Monthly -> at.minusMonths(1)
        is Cadence.Yearly -> at.minusYears(1)
    }?.toInstant()
}

/** The share of the wait from [previous] to [next] still to go at [now]: 1 just after a fire, 0 at the next. */
fun drainFraction(
    now: Instant,
    previous: Instant,
    next: Instant,
): Float {
    val whole = Duration.between(previous, next).toMillis()
    if (whole <= 0) return 0f
    return (Duration.between(now, next).toMillis() / whole.toFloat()).coerceIn(0f, 1f)
}

/** The number shown [progress] of the way from [from] to [to]. */
fun countingValue(
    from: Int,
    to: Int,
    progress: Float,
): Int = (from + (to - from) * progress.coerceIn(0f, 1f)).roundToInt()

/** Which stories of a list arrived while it was on screen: newer than the newest shown before. */
class Arrivals {
    private var newest: Instant? = null
    private val arrived = LinkedHashSet<String>()

    /** Every key that has arrived so far, after seeing [stories]. */
    fun next(stories: List<Pair<String, Instant>>): Set<String> {
        arrived += DialMath.arrivals(newest, stories)
        val latest = stories.maxOfOrNull { it.second }
        if (latest != null && newest?.isAfter(latest) != true) newest = latest
        return arrived.toSet()
    }
}
