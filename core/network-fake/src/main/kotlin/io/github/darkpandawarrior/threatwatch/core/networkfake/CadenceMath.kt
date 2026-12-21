package io.github.darkpandawarrior.threatwatch.core.networkfake

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** A validated cadence. Fields not used by [kind] are null, as the API requires. */
internal data class CadenceSpec(
    val kind: String,
    val minute: Int? = null,
    val time: LocalTime? = null,
    val dayOfWeek: Int? = null,
    val dayOfMonth: Int? = null,
    val month: Int? = null,
)

/**
 * The first instant strictly after [now] at which [spec] fires, computed in [zone] so "09:00 on Mondays"
 * means 09:00 local time (and moves with daylight saving). Realtime fires immediately.
 */
internal fun nextFireAt(spec: CadenceSpec, zone: ZoneId, now: Instant): Instant {
    val local = now.atZone(zone)
    fun ZonedDateTime.afterNow() = toInstant().isAfter(now)
    val next: ZonedDateTime =
        when (spec.kind) {
            "realtime" -> return now
            "hourly" -> {
                val candidate = local.truncatedTo(ChronoUnit.HOURS).withMinute(spec.minute!!)
                if (candidate.afterNow()) candidate else local.truncatedTo(ChronoUnit.HOURS).plusHours(1).withMinute(spec.minute)
            }
            "daily" -> {
                val candidate = local.toLocalDate().atTime(spec.time!!).atZone(zone)
                if (candidate.afterNow()) candidate else local.toLocalDate().plusDays(1).atTime(spec.time).atZone(zone)
            }
            "weekly" -> {
                val day = local.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.of(spec.dayOfWeek!! + 1)))
                val candidate = day.atTime(spec.time!!).atZone(zone)
                if (candidate.afterNow()) candidate else day.plusWeeks(1).atTime(spec.time).atZone(zone)
            }
            "monthly" -> {
                val day = local.toLocalDate().withDayOfMonth(spec.dayOfMonth!!)
                val candidate = day.atTime(spec.time!!).atZone(zone)
                if (candidate.afterNow()) candidate else day.plusMonths(1).atTime(spec.time).atZone(zone)
            }
            "yearly" -> {
                val day = LocalDate.of(local.year, spec.month!!, spec.dayOfMonth!!)
                val candidate = day.atTime(spec.time!!).atZone(zone)
                if (candidate.afterNow()) candidate else day.plusYears(1).atTime(spec.time).atZone(zone)
            }
            else -> error("unknown cadence ${spec.kind}")
        }
    return next.toInstant()
}
