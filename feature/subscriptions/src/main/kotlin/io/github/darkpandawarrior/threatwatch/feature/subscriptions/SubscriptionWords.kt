package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.domain.CadenceFormatter
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant
import java.time.ZoneId

private const val NAMED_VALUES = 3

/** The first three filter values in field order (categories by name), and how many more there are. */
internal fun namedValues(
    filters: SubscriptionFilters,
    categoryLabels: Map<String, String>,
): Pair<List<String>, Int> {
    val all =
        FilterField.entries.flatMap { field ->
            if (field == FilterField.Categories) filters[field].map { categoryLabels[it] ?: it } else filters[field]
        }
    return all.take(NAMED_VALUES) to (all.size - NAMED_VALUES).coerceAtLeast(0)
}

/** What a subscription watches, for example "Ransomware Activity, Healthcare, India +2". */
@Composable
internal fun watchedLine(
    filters: SubscriptionFilters,
    categoryLabels: Map<String, String>,
): String {
    val (named, more) = namedValues(filters, categoryLabels)
    val line = named.joinToString(", ")
    return if (more > 0) stringResource(R.string.subs_values_more, line, more) else line
}

/** When it sends, in words. Realtime follows no clock, so it has no zone either. */
@Composable
internal fun cadenceText(
    cadence: Cadence,
    zone: ZoneId,
): String = if (cadence == Cadence.Realtime) stringResource(R.string.subs_as_published) else CadenceFormatter.summary(cadence, zone)

/** The countdown to the next send, or that it is paused. Null when there is no time to count down to. */
@Composable
internal fun fireStatus(
    subscription: Subscription,
    paused: Boolean,
    now: Instant,
): String? =
    when {
        paused -> stringResource(R.string.subs_state_paused)
        subscription.cadence == Cadence.Realtime || subscription.nextFireAt == null -> null
        else -> RelativeTime.untilFire(now, subscription.nextFireAt, false)
    }
