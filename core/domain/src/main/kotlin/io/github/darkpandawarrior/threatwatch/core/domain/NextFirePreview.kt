package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Client-side ESTIMATE of the next fire time for the editor's live preview. The server is the
 * source of truth (`next_fire_at`); this applies the same rules: cadence times are local to the
 * subscription's zone, and a run fires strictly after "now". A wall-clock time that falls in a DST
 * gap fires at the shifted time (java.time's rule); one that occurs twice fires at the first.
 */
object NextFirePreview {
    /** The next fire strictly after [now], or null for [Cadence.Realtime] (it fires on demand). */
    fun next(
        cadence: Cadence,
        zone: ZoneId,
        now: Instant,
    ): Instant? {
        val local = now.atZone(zone)
        val today = local.toLocalDate()
        return when (cadence) {
            Cadence.Realtime -> null
            is Cadence.Hourly -> hourly(local, cadence.minute)
            is Cadence.Daily ->
                firstAfter(local, cadence.time, generateSequence(today) { it.plusDays(1) })
            is Cadence.Weekly ->
                firstAfter(
                    local,
                    cadence.time,
                    generateSequence(today) { it.plusDays(1) }.filter { it.dayOfWeek == cadence.day },
                )
            is Cadence.Monthly ->
                firstAfter(
                    local,
                    cadence.time,
                    generateSequence(YearMonth.from(today)) { it.plusMonths(1) }
                        .map { it.atDay(cadence.dayOfMonth) },
                )
            is Cadence.Yearly ->
                firstAfter(
                    local,
                    cadence.time,
                    generateSequence(today.year) { it + 1 }
                        .map { LocalDate.of(it, cadence.month, cadence.dayOfMonth) },
                )
        }
    }

    /**
     * Found by the local clock, hour by hour, reading a repeated hour both ways. Adding an hour to an instant is
     * not enough where an offset change is not a whole hour (Chatham, Lord Howe): it could give a time already past.
     */
    private fun hourly(
        local: ZonedDateTime,
        minute: Int,
    ): Instant {
        val hour = local.toLocalDateTime().truncatedTo(ChronoUnit.HOURS).withMinute(minute)
        return (-1L..3L)
            .flatMap { step ->
                val at = hour.plusHours(step)
                val offsets = local.zone.rules.getValidOffsets(at)
                // A skipped time runs at the shifted one, as it does for the other cadences.
                if (offsets.isEmpty()) listOf(at.atZone(local.zone).toInstant()) else offsets.map(at::toInstant)
            }.filter { it.isAfter(local.toInstant()) }
            .min()
    }

    private fun firstAfter(
        local: ZonedDateTime,
        time: LocalTime,
        dates: Sequence<LocalDate>,
    ): Instant =
        dates
            .map { ZonedDateTime.of(it, time, local.zone) }
            .first { it.isAfter(local) }
            .toInstant()
}
