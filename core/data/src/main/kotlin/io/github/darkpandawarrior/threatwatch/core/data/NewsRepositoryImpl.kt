package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.FeedDao
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailDao
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailEntity
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchJson
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/**
 * [NewsRepository] over Retrofit, with a Room cache behind two reads. There is no `withContext(Dispatchers.IO)`:
 * Retrofit's and Room's suspend functions are main-safe, and the mapping is cheap.
 *
 * What is cached:
 *  - The UNFILTERED, UNSEARCHED feed is offline-first: Room is the list, a [FeedRemoteMediator] fills it.
 *  - A filtered or searched feed (section, text or any of [FeedQuery.filters]) stays network-only. The cache holds one ordered list. Answering arbitrary
 *    section and search combinations from it, and evicting them, costs more than offline search is worth,
 *    and an error is better than a wrong cached result.
 *  - A story opened in full is written through on success and served from the cache when the server is unreachable.
 */
@Singleton
class NewsRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val reporter: ErrorReporter,
        private val feedDao: FeedDao,
        private val storyDao: StoryDetailDao,
        private val clock: Clock,
    ) : NewsRepository, FeedCacheStatus {
        private val total = MutableStateFlow<Int?>(null)
        override val feedTotal: StateFlow<Int?> = total.asStateFlow()

        /** Lists of the saved copy that are open in this process. */
        private val savedListReaders = AtomicInteger()

        private val _freshness = MutableStateFlow<FeedFreshness>(FeedFreshness.Live)
        override val freshness: StateFlow<FeedFreshness> = _freshness.asStateFlow()

        // initialLoadSize == pageSize keeps offset == position, which both feed sources rely on.
        private val config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, prefetchDistance = PREFETCH, enablePlaceholders = false)

        // A list with its own total is never the saved feed: that one reports into [feedTotal].
        override fun feed(
            query: FeedQuery,
            onTotal: ((Int) -> Unit)?,
        ): Flow<PagingData<StoryCard>> =
            if (onTotal == null && query.isCacheable) cachedFeed() else networkFeed(query, onTotal ?: { total.value = it })

        @OptIn(ExperimentalPagingApi::class)
        private fun cachedFeed(): Flow<PagingData<StoryCard>> =
            Pager(
                config = config,
                remoteMediator =
                    FeedRemoteMediator(api, feedDao, reporter, System::currentTimeMillis, onTotal = { total.value = it }, onFreshness = { _freshness.value = it }),
                pagingSourceFactory = feedDao::pagingSource,
            ).flow
                .map { data -> data.map { it.toModel() } }
                .onStart { savedListReaders.incrementAndGet() }
                .onCompletion { savedListReaders.decrementAndGet() }

        private fun networkFeed(
            query: FeedQuery,
            onTotal: (Int) -> Unit,
        ): Flow<PagingData<StoryCard>> =
            Pager(
                config = config,
                pagingSourceFactory = { FeedPagingSource(api, query, reporter, clock, onTotal) },
            ).flow

        override suspend fun sections(): Outcome<List<Section>> =
            reporter.outcome("sections", { api.getSections() }) { dto -> dto.items.map { it.toModel() } }

        override suspend fun cachedHead(limit: Int): List<StoryCard> = feedDao.head(limit).map { it.toModel() }

        override suspend fun refreshHead(): Boolean {
            val stamp = System.currentTimeMillis()
            val keys = feedDao.remoteKeys(FEED_KEY)
            if (keys != null && stamp - keys.lastRefreshedAt in 0 until FeedRemoteMediator.FRESH_FOR_MS) return true
            return when (val result = apiCall { api.getFeed(limit = PAGE_SIZE, offset = 0) }) {
                is NetworkResult.Failure -> false
                is NetworkResult.Success -> {
                    val page = result.value
                    val next = if (page.hasNext && page.items.isNotEmpty()) page.items.size else null
                    val rows = page.items.mapIndexed { i, dto -> dto.toEntity(position = i, cachedAt = stamp) }
                    // Replacing a list that was read past its first page would cut it short under the reader, so it is
                    // left for the app to refresh. Asked after the fetch, so a page loaded meanwhile counts.
                    val beingRead = savedListReaders.get() > 0 && feedDao.count() > PAGE_SIZE
                    // The same write as the mediator's REFRESH, so the app finds a fresh copy when it next opens. The
                    // total belongs to the list on screen, which reads it from the saved copy itself.
                    if (!beingRead) feedDao.replaceAll(rows, RemoteKeysEntity(FEED_KEY, next, page.count, lastRefreshedAt = stamp))
                    true
                }
            }
        }

        override suspend fun story(key: String): Outcome<Story> =
            when (val result = apiCall { api.getStory(key) }) {
                is NetworkResult.Success -> {
                    cacheStory(result.value)
                    Outcome.Success(result.value.toModel())
                }
                is NetworkResult.Failure -> {
                    // Only "cannot reach the server" falls back to the cache; a 404 or a 5xx is the server's answer.
                    val cached = if (result.error == NetworkError.NoConnection) cachedStory(key) else null
                    cached?.let { Outcome.Success(it) } ?: Outcome.Failure(reporter.convert(result.error, "story"))
                }
            }

        /** Best effort: a full disk or a closed database must not turn a good response into a failed load. */
        private suspend fun cacheStory(dto: StoryDto) {
            try {
                storyDao.upsert(StoryDetailEntity(dto.activityKey, ThreatWatchJson.encodeToString(StoryDto.serializer(), dto), System.currentTimeMillis()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reporter.recordNonFatal(e, mapOf("endpoint" to "story-cache-write"))
            }
        }

        private suspend fun cachedStory(key: String): Story? =
            try {
                storyDao.get(key)?.let { ThreatWatchJson.decodeFromString(StoryDto.serializer(), it.json).toModel() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // An unreadable row (e.g. written by a build with a different DTO) is a miss, not a crash.
                reporter.recordNonFatal(e, mapOf("endpoint" to "story-cache-read"))
                null
            }

        override suspend fun filterOptions(
            field: FilterField,
            prefix: String,
        ): Outcome<List<FilterOption>> =
            reporter.outcome("filter-options", { api.getFilterOptions(field.wireName, q = prefix.trim().ifEmpty { null }) }) { dto ->
                dto.items.map { it.toModel() }
            }

        private companion object {
            const val PAGE_SIZE = 20
            const val PREFETCH = 8
        }
    }

/** Only the plain feed is cached: no section, no search text, no filters. */
internal val FeedQuery.isCacheable: Boolean get() = sectionKey == null && text.isBlank() && filters.isEmpty
