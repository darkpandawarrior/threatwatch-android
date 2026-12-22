package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The largest offset the server takes. A page past it would fail for good, so the list ends there. */
private const val MAX_OFFSET = 10_000

/** Where the page after [count] items at [offset] starts, or null when there is none to ask for. */
internal fun nextOffset(
    offset: Int,
    count: Int,
    hasNext: Boolean,
    // An empty page with has_next=true would loop forever; treat it as the end.
): Int? = (offset + count).takeIf { hasNext && count > 0 && it <= MAX_OFFSET }

/**
 * The feed as pages of an offset/limit API. The key is the offset of the first item to load; `has_next`
 * decides whether another page exists. There is no prepend: the list only ever grows downward, and a
 * refresh reloads from the start.
 *
 * [onTotal] receives the server's `count` for this query with every page, which is what the feed header counts.
 *
 * A relative published range is turned into timestamps once per source, so every page of one list shares the
 * same window and offsets do not drift while the user scrolls. A refresh builds a new source and moves it.
 */
internal class FeedPagingSource(
    private val api: ThreatWatchApi,
    private val query: FeedQuery,
    private val reporter: ErrorReporter,
    clock: Clock,
    private val onTotal: (Int) -> Unit,
) : PagingSource<Int, StoryCard>() {
    private val published = query.filters.published.bounds(clock.instant())

    /** A story published between two loads shifts the offsets, so a page can repeat one; a repeated key crashes the list. */
    private val seen = mutableSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> {
        val offset = params.key ?: 0
        val result = apiCall { api.feedCards(query, published.first, published.second, params.loadSize, offset) }
        return when (result) {
            is NetworkResult.Failure -> LoadResult.Error(DataException(reporter.convert(result.error, "feed")))
            is NetworkResult.Success -> {
                val page = result.value
                onTotal(page.count)
                LoadResult.Page(
                    data = page.items.filter { seen.add(it.activityKey) }.map { it.toModel() },
                    prevKey = null,
                    nextKey = nextOffset(offset, page.items.size, page.hasNext),
                )
            }
        }
    }

    /** Always from the top: there is no prepend, so stories above a later starting offset could not be scrolled back to. */
    override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null
}

/**
 * The one mapping from a [FeedQuery] to the feed endpoint's parameters. The publish bounds are passed apart so
 * that a caller decides once what a relative range means.
 */
internal suspend fun ThreatWatchApi.feedCards(
    query: FeedQuery,
    publishedFrom: Instant?,
    publishedTo: Instant?,
    limit: Int,
    offset: Int,
): PageDto<StoryCardDto> {
    val filters = query.filters

    fun picked(field: FilterField) = filters.entities[field].ifEmpty { null }
    return getFeed(
        limit = limit,
        offset = offset,
        sectionKeys = query.sectionKey?.let(::listOf) ?: picked(FilterField.Categories),
        actorNames = picked(FilterField.Actors),
        malware = picked(FilterField.RansomwareFamilies),
        tools = picked(FilterField.Tools),
        techniques = picked(FilterField.Techniques),
        cves = filters.cves.ifEmpty { null },
        vendors = picked(FilterField.Vendors),
        products = picked(FilterField.Products),
        targetSectors = picked(FilterField.TargetSectors),
        targetCountries = picked(FilterField.TargetCountries),
        confidence = filters.confidence.map { it.wireName }.ifEmpty { null },
        tlp = filters.tlp.mapNotNull { it.wireName }.ifEmpty { null },
        isRansomware = filters.ransomware,
        publishedFrom = publishedFrom?.toString(),
        publishedTo = publishedTo?.toString(),
        q = query.text.trim().ifEmpty { null },
    )
}

/** `from` and `to` as the server wants them. Relative ranges are cut to whole seconds. */
private fun PublishedRange.bounds(now: Instant): Pair<Instant?, Instant?> =
    when (this) {
        PublishedRange.AnyTime -> null to null
        is PublishedRange.Within -> now.minus(duration).truncatedTo(ChronoUnit.SECONDS) to null
        is PublishedRange.Between -> from to to
    }

/** The TLP 2.0 spelling; the API document shows only `Clear` (see API_NOTES). */
private val Tlp.wireName: String?
    get() =
        when (this) {
            Tlp.Clear -> "Clear"
            Tlp.Green -> "Green"
            Tlp.Amber -> "Amber"
            Tlp.AmberStrict -> "Amber+Strict"
            Tlp.Red -> "Red"
            Tlp.Unknown -> null
        }
