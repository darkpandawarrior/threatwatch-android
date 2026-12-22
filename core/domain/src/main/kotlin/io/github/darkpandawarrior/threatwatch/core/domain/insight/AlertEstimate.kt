package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.domain.NextFirePreview
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * What to ask for to estimate a subscription: stories published from [from] to [to]. [boundaries] are the past
 * check times that cut that range into windows, null where alerts cannot be counted from them.
 */
data class EstimatePlan(
    val from: Instant,
    val to: Instant,
    val boundaries: List<Instant>?,
)

/** What the past checks would have sent: [alerts] pushes holding [stories] stories, [largest] in the fullest one. */
data class AlertEstimate(
    val stories: Int,
    val alerts: Int,
    val largest: Int,
)

private const val HOURLY_CHECKS = 168
private const val DAILY_CHECKS = 7
private const val WEEKLY_CHECKS = 4

/**
 * Replays [cadence] over the recent past: the last 168 hourly, 7 daily or 4 weekly complete windows. Realtime and
 * an incomplete cadence (null) look back 7 days, monthly and yearly 30, without windows.
 */
fun planEstimate(
    cadence: Cadence?,
    zone: ZoneId,
    now: Instant,
): EstimatePlan =
    when (cadence) {
        is Cadence.Hourly -> replay(cadence, zone, now, HOURLY_CHECKS, reach = Duration.ofDays(8))
        is Cadence.Daily -> replay(cadence, zone, now, DAILY_CHECKS, reach = Duration.ofDays(9))
        is Cadence.Weekly -> replay(cadence, zone, now, WEEKLY_CHECKS, reach = Duration.ofDays(36))
        is Cadence.Monthly, is Cadence.Yearly -> lookBack(now, Duration.ofDays(30))
        Cadence.Realtime, null -> lookBack(now, Duration.ofDays(7))
    }

private fun lookBack(
    now: Instant,
    span: Duration,
) = EstimatePlan(from = now.minus(span), to = now, boundaries = null)

/** [reach] has to be long enough to hold one check more than [windows]. */
private fun replay(
    cadence: Cadence,
    zone: ZoneId,
    now: Instant,
    windows: Int,
    reach: Duration,
): EstimatePlan {
    val checks =
        generateSequence(NextFirePreview.next(cadence, zone, now.minus(reach))) { NextFirePreview.next(cadence, zone, it) }
            .takeWhile { it <= now }
            .toList()
            .takeLast(windows + 1)
    return EstimatePlan(from = checks.first(), to = checks.last(), boundaries = checks)
}

/**
 * Counts stories into the windows between [boundaries]. A window holds its first boundary and not its last, so a
 * story exactly on the final one belongs to the next, unfinished window. A story with an unreadable time (the
 * epoch) is counted but falls in no window.
 */
fun estimateAlerts(
    boundaries: List<Instant>,
    published: List<Instant>,
): AlertEstimate {
    val perWindow = boundaries.zipWithNext { from, to -> published.count { it >= from && it < to } }
    return AlertEstimate(
        stories = perWindow.sum() + published.count { it == Instant.EPOCH },
        alerts = perWindow.count { it > 0 },
        largest = perWindow.maxOrNull() ?: 0,
    )
}
