package io.github.darkpandawarrior.threatwatch.feature.alerts

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.TimeZone

/**
 * "22 Dec, 09:00 to 15:00 IST" (same day) or "21 Dec 22:00 to 22 Dec 04:00 IST". Always in the device's zone and
 * always labelled with it: the server's window is UTC, and an unlabelled local time would be easy to
 * misread. 24-hour clock on purpose: it is unambiguous across locales.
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
    // java.util.TimeZone names first: on Android they carry "IST" and "India Standard Time" where the java.time
    // ZoneId names for the same zone can come back as a bare offset (seen on the emulator, en-US, Asia/Kolkata).
    val tz = TimeZone.getTimeZone(zone)
    // Named for the clocks in force at the end: a summer time under the winter name is read an hour wrong.
    val summer = zone.rules.isDaylightSavings(end)
    val label =
        zoneLabel(
            short = tz.getDisplayName(summer, TimeZone.SHORT, locale).takeIf { it.isNotBlank() } ?: zone.getDisplayName(TextStyle.SHORT, locale),
            full = tz.getDisplayName(summer, TimeZone.LONG, locale).takeIf { it.isNotBlank() } ?: zone.getDisplayName(TextStyle.FULL, locale),
            fallback = e.format(DateTimeFormatter.ofPattern("zzz", locale)),
            zoneId = zone.id,
        )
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

/**
 * The name a person would say for a zone. Some devices (ICU with an ambiguous abbreviation, like IST) answer the short
 * form with a bare offset such as "GMT+05:30"; then the full name ("India Standard Time") reads better. The offset
 * [fallback] is what is left when the platform knows no name at all.
 */
fun zoneLabel(
    short: String,
    full: String,
    fallback: String,
    zoneId: String,
): String {
    fun String.isName() = isNotBlank() && this != zoneId && !startsWith("GMT") && !startsWith("UTC+") && !startsWith("UTC-")
    return when {
        short == "UTC" || short == "GMT" -> short
        short.isName() -> short
        full.isName() -> full
        else -> fallback
    }
}
