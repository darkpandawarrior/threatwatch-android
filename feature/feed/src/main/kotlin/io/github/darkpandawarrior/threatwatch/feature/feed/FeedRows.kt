package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Immutable
import androidx.paging.PagingData
import androidx.paging.TerminalSeparatorType
import androidx.paging.filter
import androidx.paging.insertSeparators
import androidx.paging.map
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.time.LocalDate
import java.time.ZoneId

/** One row of the feed list: a day heading, or a story published on that day. [key] is stable and unique. */
@Immutable
sealed interface FeedRow {
    val key: String
    val day: LocalDate

    data class Day(
        override val day: LocalDate,
        override val key: String = "day:$day",
        /** The query these rows answer; null where nothing asks. */
        val query: FeedQuery? = null,
    ) : FeedRow

    data class Story(
        val card: StoryCard,
        override val day: LocalDate,
    ) : FeedRow {
        override val key: String get() = card.activityKey
    }
}

/**
 * Puts a [FeedRow.Day] above the first story of each day in [zone].
 *
 * The API does not promise newest-first order, so a day can come round again. A second heading then takes a key
 * that also names the story under it, because a lazy list fails on a repeated key.
 *
 * The heading above the very first story only needs the paging source to have nothing earlier: a saved copy shown
 * while the server is unreachable must still be headed.
 */
internal fun PagingData<StoryCard>.groupedByDay(
    zone: ZoneId,
    query: FeedQuery? = null,
): PagingData<FeedRow> {
    val headed = HashSet<LocalDate>()
    return map { FeedRow.Story(it, it.publishedAt.atZone(zone).toLocalDate()) }
        .insertSeparators<FeedRow.Story, FeedRow>(TerminalSeparatorType.SOURCE_COMPLETE) { before, after ->
            when {
                after == null || before?.day == after.day -> null
                headed.add(after.day) -> FeedRow.Day(after.day, query = query)
                else -> FeedRow.Day(after.day, "day:${after.day}:${after.key}", query)
            }
        }
}

/** Drops the stories of the collapsed days and keeps their headings, so each one can be opened again. */
internal fun PagingData<FeedRow>.without(collapsed: Set<LocalDate>): PagingData<FeedRow> =
    filter { it !is FeedRow.Story || it.day !in collapsed }
