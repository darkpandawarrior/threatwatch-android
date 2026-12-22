package io.github.darkpandawarrior.threatwatch.feature.insights

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/** "15 Dec, 14:00" */
internal fun formatMoment(
    at: Instant,
    zone: ZoneId,
    locale: Locale,
): String = DateTimeFormatter.ofPattern("d MMM, HH:mm", locale).format(at.atZone(zone))

/**
 * The zone as a person would say it, "IST" or "India Standard Time": some devices answer the short form with a bare
 * offset. Taken at [at], so a range across a clock change is labelled by its end.
 *
 * The alerts feature names zones the same way. Features cannot depend on each other, so this is a second copy
 * until the two share one in core.
 */
internal fun zoneName(
    zone: ZoneId,
    at: Instant,
    locale: Locale,
): String {
    val names = TimeZone.getTimeZone(zone)
    val summer = zone.rules.isDaylightSavings(at)
    val short = names.getDisplayName(summer, TimeZone.SHORT, locale)
    val offset = short.startsWith("GMT+") || short.startsWith("GMT-")
    return if (offset) names.getDisplayName(summer, TimeZone.LONG, locale) else short
}
