package io.github.darkpandawarrior.threatwatch.core.domain.insight

import java.time.Duration
import java.time.Instant

/**
 * How long the stories behind an alert take to read. [timed] of the [shown] stories have a reading time and
 * [minutes] is their sum; [total] is how many the server says there are.
 */
data class ReadingTime(
    val minutes: Int,
    val timed: Int,
    val shown: Int,
    val total: Int,
)

/**
 * [minutes] has one entry per story on screen, 0 where the time is unknown. Null when there is nothing worth
 * adding up: one story or none on screen (its card already says), or no known time.
 */
fun readingTime(
    minutes: List<Int>,
    total: Int,
): ReadingTime? {
    val known = minutes.filter { it > 0 }
    if (minutes.size <= 1 || known.isEmpty()) return null
    return ReadingTime(minutes = known.sum(), timed = known.size, shown = minutes.size, total = total)
}

/**
 * [age] is how long ago the alert's time range ended, null when too old or too odd to say. [sentAfter] is how
 * long after the range the push went out, null unless that is worth mentioning.
 */
data class AlertTiming(
    val age: Duration?,
    val sentAfter: Duration?,
)

private val OLDEST_AGE = Duration.ofDays(7)

/** How far behind the end of the range a phone's clock may be before its age is not believed. */
private val CLOCK_SLACK = Duration.ofMinutes(2)
private val NOTABLE_DELAY = Duration.ofMinutes(5)

fun alertTiming(
    windowEnd: Instant,
    sentAt: Instant?,
    now: Instant,
): AlertTiming {
    // An unreadable time arrives as the epoch; nothing can be measured from it.
    if (windowEnd == Instant.EPOCH) return AlertTiming(age = null, sentAfter = null)
    val since = Duration.between(windowEnd, now)
    val age = if (since > OLDEST_AGE || since < CLOCK_SLACK.negated()) null else maxOf(since, Duration.ZERO)
    val delay = sentAt?.let { Duration.between(windowEnd, it) }
    return AlertTiming(age = age, sentAfter = delay?.takeIf { it >= NOTABLE_DELAY })
}
