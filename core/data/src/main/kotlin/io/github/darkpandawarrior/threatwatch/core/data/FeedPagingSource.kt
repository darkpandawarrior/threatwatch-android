package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall

/**
 * The feed as pages of an offset/limit API. The key is the offset of the first item to load; `has_next`
 * decides whether another page exists. There is no prepend: the list only ever grows downward, and a
 * refresh reloads from the start.
 *
 * [onTotal] receives the server's `count` for this query with every page, which is what the feed header counts.
 */
internal class FeedPagingSource(
    private val api: ThreatWatchApi,
    private val query: FeedQuery,
    private val reporter: ErrorReporter,
    private val onTotal: (Int) -> Unit,
) : PagingSource<Int, StoryCard>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> {
        val offset = params.key ?: 0
        val result =
            apiCall {
                api.getFeed(
                    limit = params.loadSize,
                    offset = offset,
                    sectionKeys = query.sectionKey?.let(::listOf),
                    q = query.text.trim().ifEmpty { null },
                )
            }
        return when (result) {
            is NetworkResult.Failure -> LoadResult.Error(DataException(reporter.convert(result.error, "feed")))
            is NetworkResult.Success -> {
                val page = result.value
                onTotal(page.count)
                val loaded = offset + page.items.size
                LoadResult.Page(
                    data = page.items.map { it.toModel() },
                    prevKey = null,
                    // An empty page with has_next=true would loop forever; treat it as the end.
                    nextKey = if (page.hasNext && page.items.isNotEmpty()) loaded else null,
                )
            }
        }
    }

    /** Positions equal offsets (pages are contiguous from 0), so restart a little above the anchor. */
    override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? =
        state.anchorPosition?.let { (it - state.config.initialLoadSize / 2).coerceAtLeast(0) }
}
