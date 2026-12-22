package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange

/** What the draft would have sent. It informs the choice and never stands in the way of saving. */
@Composable
internal fun EstimateSection(
    estimate: EstimateState,
    paused: Boolean,
    onRetry: () -> Unit,
    onSeeStories: (FeedFilters) -> Unit,
) {
    if (estimate == EstimateState.Hidden) return
    Column(
        Modifier.padding(top = DesignTokens.Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
    ) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        val body = MaterialTheme.typography.bodyMedium
        when (estimate) {
            EstimateState.Hidden -> Unit
            EstimateState.NoFilter -> Text(stringResource(R.string.subs_estimate_no_filter), style = body, color = quiet)
            EstimateState.Loading -> Text(stringResource(R.string.subs_estimate_loading), style = body, color = quiet)
            EstimateState.Failed -> {
                Text(stringResource(R.string.subs_estimate_failed), style = body)
                LinkButton(stringResource(R.string.subs_retry), onRetry)
            }
            is EstimateState.Ready -> {
                Text(estimateSentence(estimate.line), style = body)
                Text(stringResource(R.string.subs_estimate_footnote), style = MaterialTheme.typography.bodySmall, color = quiet)
                if (estimate.line !is EstimateLine.Nothing) {
                    LinkButton(stringResource(R.string.subs_estimate_see)) {
                        onSeeStories(FeedFilters(entities = estimate.filters, published = PublishedRange.Between(estimate.from, estimate.to)))
                    }
                }
            }
        }
        if (paused) Text(stringResource(R.string.subs_estimate_paused), style = body, color = quiet)
    }
}

@Composable
private fun LinkButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues()) { Text(text) }
}

@Composable
private fun estimateSentence(line: EstimateLine): String =
    when (line) {
        is EstimateLine.Sent ->
            stringResource(
                when (line.kind) {
                    CadenceKind.Hourly -> R.string.subs_estimate_hourly
                    CadenceKind.Weekly -> R.string.subs_estimate_weekly
                    else -> R.string.subs_estimate_daily
                },
                line.checks,
                pluralStringResource(R.plurals.subs_estimate_alerts, line.alerts, line.alerts),
                pluralStringResource(R.plurals.subs_estimate_stories, line.stories, line.stories),
                line.largest,
            )
        is EstimateLine.Realtime -> pluralStringResource(R.plurals.subs_estimate_realtime, line.stories, line.stories, line.span.text())
        is EstimateLine.Matched -> pluralStringResource(R.plurals.subs_estimate_matched, line.stories, line.stories, line.span.text())
        is EstimateLine.Nothing -> stringResource(R.string.subs_estimate_nothing, line.span.text())
        is EstimateLine.TooMany -> stringResource(R.string.subs_estimate_many, line.span.text())
    }

@Composable
private fun Span.text(): String = pluralStringResource(if (weeks) R.plurals.subs_span_weeks else R.plurals.subs_span_days, amount, amount)
