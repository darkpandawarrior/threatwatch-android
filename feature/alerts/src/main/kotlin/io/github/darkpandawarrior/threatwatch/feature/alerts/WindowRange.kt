package io.github.darkpandawarrior.threatwatch.feature.alerts

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * "22 Dec, 09:00 to 15:00 IST" (same day) or "21 Dec 22:00 to 22 Dec 04:00 IST". Always in the device's zone and
 * always labelled with it: the server's window is UTC, and an unlabelled local time is a bug waiting to be
 * filed. 24-hour clock on purpose: it is unambiguous across locales.
 */
fun formatWindowRange(
    start: Instant,
    end: Instant,
    zone: ZoneId,
    locale: Locale = Locale.getDefault(),
): String {
    val s = start.atZone(zone)
    val e = end.atZone(zone)
    val day = DateTimeFormatter.ofPattern("d MMM", locale)
    val time = DateTimeFormatter.ofPattern("HH:mm", locale)
    val label = zone.getDisplayName(TextStyle.SHORT, locale).let { if (it == zone.id) e.format(DateTimeFormatter.ofPattern("zzz", locale)) else it }
    return if (s.toLocalDate() == e.toLocalDate()) {
        "${s.format(day)}, ${s.format(time)} to ${e.format(time)} $label"
    } else {
        "${s.format(day)} ${s.format(time)} to ${e.format(day)} ${e.format(time)} $label"
    }
}

/**
 * Where a story sits on the window's timeline, 0..1, or null when it was published outside the window (a story
 * can be matched on a later edit). A zero-length window puts everything at the start.
 */
fun timelinePosition(
    start: Instant,
    end: Instant,
    publishedAt: Instant,
): Float? {
    if (publishedAt.isBefore(start) || publishedAt.isAfter(end)) return null
    val span = Duration.between(start, end).toMillis()
    if (span <= 0) return 0f
    return (Duration.between(start, publishedAt).toMillis().toFloat() / span).coerceIn(0f, 1f)
}
