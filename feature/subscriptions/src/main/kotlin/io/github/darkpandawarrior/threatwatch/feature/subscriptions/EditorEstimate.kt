package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EstimatePlan
import io.github.darkpandawarrior.threatwatch.core.domain.insight.estimateAlerts
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant

/** One sample holds at most this many stories; past it, windows cannot be counted. */
private const val SAMPLE_LIMIT = 50

/** How far back the figures reach, in the words the plan uses. */
data class Span(
    val amount: Int,
    val weeks: Boolean = false,
)

/** The one sentence about what a draft would have sent. */
sealed interface EstimateLine {
    /** The past [checks] of a schedule, replayed. */
    data class Sent(
        val kind: CadenceKind,
        val checks: Int,
        val alerts: Int,
        val stories: Int,
        val largest: Int,
    ) : EstimateLine

    data class Realtime(val stories: Int, val span: Span) : EstimateLine

    /** A count alone: monthly, yearly, or a schedule that is not finished. */
    data class Matched(val stories: Int, val span: Span) : EstimateLine

    data class Nothing(val span: Span) : EstimateLine

    data class TooMany(val span: Span) : EstimateLine
}

sealed interface EstimateState {
    /** The subscription being edited has not loaded. */
    data object Hidden : EstimateState

    data object NoFilter : EstimateState

    data object Loading : EstimateState

    data object Failed : EstimateState

    /** [filters], [from] and [to] are what "See these stories" opens. */
    data class Ready(
        val line: EstimateLine,
        val filters: SubscriptionFilters,
        val from: Instant,
        val to: Instant,
    ) : EstimateState
}

/** [cadence] is null while the schedule is unfinished; [plan] is what [sample] was asked for. */
fun estimateLine(
    cadence: Cadence?,
    plan: EstimatePlan,
    sample: CardSample,
): EstimateLine {
    val span =
        when (cadence) {
            is Cadence.Weekly -> Span(4, weeks = true)
            is Cadence.Monthly, is Cadence.Yearly -> Span(30)
            else -> Span(7)
        }
    if (sample.serverCount > SAMPLE_LIMIT) return EstimateLine.TooMany(span)
    if (sample.serverCount == 0) return EstimateLine.Nothing(span)
    val boundaries = plan.boundaries
    return when {
        cadence != null && boundaries != null -> {
            val replay = estimateAlerts(boundaries, sample.cards.map { it.publishedAt })
            if (replay.alerts == 0) {
                EstimateLine.Nothing(span)
            } else {
                EstimateLine.Sent(cadence.kind, boundaries.size - 1, replay.alerts, replay.stories, replay.largest)
            }
        }
        cadence == Cadence.Realtime -> EstimateLine.Realtime(sample.serverCount, span)
        else -> EstimateLine.Matched(sample.serverCount, span)
    }
}
