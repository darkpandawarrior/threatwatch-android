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
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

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
        val result =
            apiCall {
                val filters = query.filters

                fun picked(field: FilterField) = filters.entities[field].ifEmpty { null }
                api.getFeed(
                    limit = params.loadSize,
                    offset = offset,
                    sectionKeys = query.sectionKey?.let(::listOf) ?: picked(FilterField.Categories),
                    actorNames = picked(FilterField.Actors),
                    malware = picked(FilterField.RansomwareFamilies),
                    tools = picked(FilterField.Tools),
                    techniques = picked(FilterField.Techniques),
                    vendors = picked(FilterField.Vendors),
                    products = picked(FilterField.Products),
                    targetSectors = picked(FilterField.TargetSectors),
                    targetCountries = picked(FilterField.TargetCountries),
                    confidence = filters.confidence.map { it.wireName }.ifEmpty { null },
                    tlp = filters.tlp.mapNotNull { it.wireName }.ifEmpty { null },
                    isRansomware = filters.ransomware,
                    publishedFrom = published.first?.toString(),
                    publishedTo = published.second?.toString(),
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
                    data = page.items.filter { seen.add(it.activityKey) }.map { it.toModel() },
                    prevKey = null,
                    // An empty page with has_next=true would loop forever; treat it as the end.
                    nextKey = if (page.hasNext && page.items.isNotEmpty()) loaded else null,
                )
            }
        }
    }

    /** Always from the top: there is no prepend, so stories above a later starting offset could not be scrolled back to. */
    override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null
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
