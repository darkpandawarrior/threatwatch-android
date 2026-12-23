package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.ColumnBars
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal const val ACTIVITY_DAYS = 14

/** Pages of 50. One page put every match of a busy watch on today. */
internal const val ACTIVITY_PAGES = 4

/** Matches per day for the last [ACTIVITY_DAYS] days, oldest first and today last. */
sealed interface MatchActivity {
    data object Loading : MatchActivity

    data object Failed : MatchActivity

    data class Loaded(
        val counts: List<Int>,
        val today: LocalDate,
        /** How many stories were counted, and how many the server says there are. */
        val counted: Int,
        val total: Int,
    ) : MatchActivity {
        fun day(index: Int): LocalDate = today.minusDays((counts.size - 1 - index).toLong())
    }
}

/** Sorts the sample into the days of [zone]. A story outside the window is not counted. */
fun matchActivity(
    sample: CardSample,
    today: LocalDate,
    zone: ZoneId,
): MatchActivity.Loaded {
    val days = sample.cards.map { it.publishedAt.atZone(zone).toLocalDate() }.groupingBy { it }.eachCount()
    val counts = (ACTIVITY_DAYS - 1 downTo 0).map { days[today.minusDays(it.toLong())] ?: 0 }
    return MatchActivity.Loaded(counts, today, counted = sample.cards.size, total = maxOf(sample.serverCount, sample.cards.size))
}

@Composable
internal fun MatchActivityChart(
    activity: MatchActivity,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val date = DateTimeFormatter.ofPattern("d MMM")
    val loaded = activity as? MatchActivity.Loaded
    val counts = loaded?.counts ?: List(ACTIVITY_DAYS) { 0 }
    val most = counts.max().coerceAtLeast(1)
    // What the bars show, day by day, for a reader who cannot see them.
    val spoken = loaded?.let { all -> all.counts.indices.joinToString(", ") { "${date.format(all.day(it))}: ${all.counts[it]}" } }
    val chartLabel = spoken?.let { stringResource(R.string.subs_activity_description, it) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        Text(stringResource(R.string.subs_activity_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        ColumnBars(
            counts.map { it / most.toFloat() },
            Modifier.testTag("match-activity").clearAndSetSemantics { chartLabel?.let { contentDescription = it } },
        )
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.labelSmall
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Text(loaded?.let { date.format(it.day(0)) }.orEmpty(), style = style, color = color)
            Text(stringResource(R.string.subs_activity_today), style = style, color = color)
        }
        val words =
            when (activity) {
                MatchActivity.Loading -> stringResource(R.string.subs_activity_loading)
                MatchActivity.Failed -> stringResource(R.string.subs_activity_failed)
                is MatchActivity.Loaded -> activitySentence(activity, date)
            }
        // Two lines are held from the start, so the list below does not move when the count lands.
        Text(words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2)
        if (activity == MatchActivity.Failed) TextButton(onClick = onRetry) { Text(stringResource(R.string.subs_activity_retry)) }
    }
}

@Composable
private fun activitySentence(
    activity: MatchActivity.Loaded,
    date: DateTimeFormatter,
): String {
    val sum = activity.counts.sum()
    val partial = activity.total > activity.counted
    if (sum == 0 && !partial) return stringResource(R.string.subs_activity_none)
    val busiest = activity.counts.indices.maxBy { activity.counts[it] }
    val counted = stringResource(R.string.subs_activity_sum, sum, date.format(activity.day(busiest)), activity.counts[busiest])
    return if (partial) counted + " " + stringResource(R.string.subs_activity_partial, activity.counted, activity.total) else counted
}
