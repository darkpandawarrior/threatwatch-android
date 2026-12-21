package io.github.darkpandawarrior.threatwatch.core.domain

import java.time.Duration
import java.time.Instant

object RelativeTime {
    /**
     * Countdown text for a subscription's next fire. Paused wins over everything; a null [fireAt]
     * means nothing is scheduled (realtime). Resolution is a minute, rounded down, with zero parts
     * omitted: "in 45m", "in 3h 12m", "in 3d 4h", "in 1d".
     */
    fun untilFire(
        now: Instant,
        fireAt: Instant?,
        isPaused: Boolean,
    ): String {
        if (isPaused) return "Paused"
        if (fireAt == null) return "Fires on demand"
        if (!fireAt.isAfter(now)) return "Due now"
        val minutes = Duration.between(now, fireAt).toMinutes()
        if (minutes < 1) return "in <1m"
        val days = minutes / MINUTES_PER_DAY
        val hours = minutes % MINUTES_PER_DAY / MINUTES_PER_HOUR
        val mins = minutes % MINUTES_PER_HOUR
        val parts =
            if (days > 0) {
                listOf(days to "d", hours to "h")
            } else {
                listOf(hours to "h", mins to "m")
            }
        return "in " + parts.filter { it.first > 0 }.joinToString(" ") { "${it.first}${it.second}" }
    }

    /**
     * How long ago something was published, for a story card: "just now", "12m ago", "3h ago", "2d ago",
     * and past a week the calendar date ("20 Dec"). Future instants (clock skew) read as "just now".
     */
    fun ago(
        now: Instant,
        past: Instant,
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): String {
        val minutes = Duration.between(past, now).toMinutes()
        return when {
            minutes < 1 -> "just now"
            minutes < MINUTES_PER_HOUR -> "${minutes}m ago"
            minutes < MINUTES_PER_DAY -> "${minutes / MINUTES_PER_HOUR}h ago"
            minutes < MINUTES_PER_WEEK -> "${minutes / MINUTES_PER_DAY}d ago"
            else -> past.atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))
        }
    }

    private const val MINUTES_PER_WEEK = 7 * 24 * 60L
    private const val MINUTES_PER_HOUR = 60L
    private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
}
