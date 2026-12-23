package io.github.darkpandawarrior.threatwatch.core.testing

import androidx.paging.PagingData
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import java.time.Instant

/**
 * A scriptable [NewsRepository]. [feedCalls] records every query a collector STARTED (so a test can count
 * the requests a burst of typing really made), [feedCompleted] the ones whose page was actually delivered
 * (a cancelled slow query never appears there), and [feedDelayMs] makes chosen queries slow.
 */
class FakeNewsRepository : NewsRepository {
    val feedCalls = mutableListOf<FeedQuery>()
    val feedCompleted = mutableListOf<FeedQuery>()
    var feedDelayMs: (FeedQuery) -> Long = { 0 }
    var feedStories: (FeedQuery) -> List<StoryCard> = { q -> listOf(card("${q.sectionKey.orEmpty()}|${q.text}")) }

    var sectionsResults: ArrayDeque<Outcome<List<Section>>> = ArrayDeque(listOf(Outcome.Success(emptyList())))
    var storyResults: ArrayDeque<Outcome<Story>> = ArrayDeque()
    var storyCalls = 0
    var cacheClears = 0

    override suspend fun clearCache() {
        cacheClears++
    }

    private val total = MutableStateFlow<Int?>(null)
    override val feedTotal: StateFlow<Int?> = total

    override fun feed(
        query: FeedQuery,
        onTotal: ((Int) -> Unit)?,
    ): Flow<PagingData<StoryCard>> =
        flow {
            feedCalls += query
            delay(feedDelayMs(query))
            feedCompleted += query
            val stories = feedStories(query)
            if (onTotal == null) total.value = stories.size else onTotal(stories.size)
            emit(PagingData.from(stories))
        }

    override suspend fun sections(): Outcome<List<Section>> =
        if (sectionsResults.size > 1) sectionsResults.removeFirst() else sectionsResults.first()

    var widgetStories: List<StoryCard>? = emptyList()

    /** Runs while the widget's request is being answered. */
    var onWidgetHead: () -> Unit = {}

    override suspend fun widgetHead(limit: Int): List<StoryCard>? {
        onWidgetHead()
        return widgetStories?.take(limit)
    }

    /** Every [search] that STARTED, and the ones that finished (a cancelled slow one never does). */
    val searchCalls = mutableListOf<String>()
    val searchCompleted = mutableListOf<String>()
    var searchDelayMs: (String) -> Long = { 0 }
    var searchResult: (String) -> Outcome<CardSample> = { Outcome.Success(CardSample(listOf(card(it)), 1)) }

    override suspend fun search(
        text: String,
        limit: Int,
    ): Outcome<CardSample> {
        searchCalls += text
        delay(searchDelayMs(text))
        searchCompleted += text
        return searchResult(text)
    }

    override suspend fun story(key: String): Outcome<Story> {
        storyCalls++
        return storyResults.removeFirstOrNull() ?: Outcome.Failure(DataError.NotFound)
    }

    /** Every type-ahead lookup a collector STARTED, and the ones that finished (a cancelled slow one never does). */
    val filterCalls = mutableListOf<Pair<FilterField, String>>()
    val filterCompleted = mutableListOf<Pair<FilterField, String>>()
    var filterDelayMs: (FilterField, String) -> Long = { _, _ -> 0 }
    var filterResult: (FilterField, String) -> Outcome<List<FilterOption>> = { _, _ -> Outcome.Success(emptyList()) }

    override suspend fun filterOptions(
        field: FilterField,
        prefix: String,
    ): Outcome<List<FilterOption>> {
        filterCalls += field to prefix
        delay(filterDelayMs(field, prefix))
        filterCompleted += field to prefix
        return filterResult(field, prefix)
    }
}

fun card(
    key: String,
    section: String = "Ransomware",
) = StoryCard(
    activityKey = key,
    title = "Title $key",
    atAGlance = "Glance $key",
    publishedAt = Instant.parse("2026-12-20T10:00:00Z"),
    sectionLabel = section,
    readTimeMinutes = 3,
)

fun story(key: String = "k1") =
    Story(
        activityKey = key,
        title = "Title $key",
        summary = "Summary",
        source = "Example Source",
        sourceUrl = "https://example.org/$key",
        tlp = Tlp.Amber,
        isRansomware = true,
        actorNames = listOf("Qilin"),
        sectionLabel = "Ransomware",
        malware = emptyList(),
        tools = emptyList(),
        techniques = listOf("T1486"),
        cves = listOf("CVE-2026-0001"),
        vendors = emptyList(),
        products = emptyList(),
        targetSectors = emptyList(),
        targetCountries = emptyList(),
        publishedAt = Instant.parse("2026-12-20T10:00:00Z"),
        analystObservation = "Observation",
        atAGlance = "Glance",
        howTheAttackWorks = "How",
        readTimeMinutes = 3,
    )
