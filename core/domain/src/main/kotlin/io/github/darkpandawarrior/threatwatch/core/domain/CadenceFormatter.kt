package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Human text for a cadence, e.g. "Weekly, Mondays 09:00, Asia/Kolkata". */
object CadenceFormatter {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    /** Day and month names follow [locale]; ordinals ("5th") are English only. */
    fun summary(
        cadence: Cadence,
        zone: ZoneId,
        locale: Locale = Locale.ENGLISH,
    ): String {
        val body =
            when (cadence) {
                Cadence.Realtime -> "Realtime"
                is Cadence.Hourly -> "Hourly at :${cadence.minute.toString().padStart(2, '0')}"
                is Cadence.Daily -> "Daily, ${cadence.time.text()}"
                is Cadence.Weekly -> "Weekly, ${cadence.day.plural(locale)} ${cadence.time.text()}"
                is Cadence.Monthly ->
                    "Monthly, on the ${ordinal(cadence.dayOfMonth)} at ${cadence.time.text()}"
                is Cadence.Yearly ->
                    "Yearly, ${cadence.dayOfMonth} ${cadence.month.name(locale)} at ${cadence.time.text()}"
            }
        return "$body, ${zone.id}"
    }

    /** 1st, 2nd, 3rd, 4th ... 11th, 12th, 13th ... 21st, 22nd, 23rd. */
    fun ordinal(n: Int): String {
        val suffix =
            if (n % 100 in 11..13) {
                "th"
            } else {
                when (n % 10) {
                    1 -> "st"
                    2 -> "nd"
                    3 -> "rd"
                    else -> "th"
                }
            }
        return "$n$suffix"
    }

    private fun LocalTime.text(): String = format(timeFormat)

    private fun DayOfWeek.plural(locale: Locale): String = getDisplayName(TextStyle.FULL, locale) + "s"

    private fun Month.name(locale: Locale): String = getDisplayName(TextStyle.FULL, locale)
}
