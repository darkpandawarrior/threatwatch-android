package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import io.github.darkpandawarrior.threatwatch.core.data.live.FeedHead
import io.github.darkpandawarrior.threatwatch.core.data.live.HeadCheck
import io.github.darkpandawarrior.threatwatch.core.data.live.LONGEST_SERVER_WAIT
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.FeedDao
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailDao
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailEntity
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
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
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import io.github.darkpandawarrior.threatwatch.core.domain.DefaultDispatcher
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchJson
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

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
 *
 * As [FeedHead] it also answers the live check: [check] asks for the first page and holds what is new, and
 * [show] saves that on top of the cached list, so nothing moves until the reader is ready for it.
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
        private val secretBox: SecretBox,
        @DefaultDispatcher private val compute: CoroutineDispatcher,
    ) : NewsRepository, FeedCacheStatus, FeedHead {

        private val total = MutableStateFlow<Int?>(null)
        override val feedTotal: StateFlow<Int?> = total.asStateFlow()

        /** Lists of the saved copy that are open in this process. */
        private val savedListReaders = AtomicInteger()

        private val _freshness = MutableStateFlow<FeedFreshness>(FeedFreshness.Live)

        /** What the last request for the saved feed came to. The screen is told [SavedFeedStatus], which knows the network too. */
        override val freshness: StateFlow<FeedFreshness> = _freshness.asStateFlow()

        /** When the saved copy was last current; null with nothing saved. */
        val savedAt: Flow<Instant?> = feedDao.refreshedAt(FEED_KEY).map { at -> at?.let(Instant::ofEpochMilli) }

        private val answered = MutableStateFlow<Instant?>(null)
        override val answeredAt: StateFlow<Instant?> = answered.asStateFlow()

        private val newKeys = MutableStateFlow(emptySet<String>())
        override val waiting: StateFlow<Set<String>> = newKeys.asStateFlow()

        /** The first page as the last check got it, while some of it waits to be shown. */
        private var waitingPage: PageDto<StoryCardDto>? = null
        private val headLock = Mutex()

        /** Moved on by [clearCache]. An answer asked for before that belongs to a session that has ended. */
        @Volatile
        private var clears = 0

        // For the network lists: initialLoadSize == pageSize keeps offset == position, which that source relies on.
        private val config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, prefetchDistance = PREFETCH, enablePlaceholders = false)

        // A list with its own total is never the saved feed: that one reports into [feedTotal].
        override fun feed(
            query: FeedQuery,
            onTotal: ((Int) -> Unit)?,
        ): Flow<PagingData<StoryCard>> =
            if (onTotal == null && query.isCacheable) cachedFeed() else networkFeed(query, onTotal ?: { total.value = it })

        /**
         * The saved feed is read again around the reader every time a page is added. Three pages at once, so the
         * rows on a tall screen are all in the new window and the list does not move under them.
         */
        private val cachedConfig =
            PagingConfig(
                pageSize = PAGE_SIZE,
                initialLoadSize = PAGE_SIZE * 3,
                prefetchDistance = PREFETCH,
                enablePlaceholders = false,
            )

        @OptIn(ExperimentalPagingApi::class)
        private fun cachedFeed(): Flow<PagingData<StoryCard>> =
            Pager(
                config = cachedConfig,
                remoteMediator = savedFeedMediator(),
                pagingSourceFactory = { KeepPlacePagingSource(feedDao.pagingSource()) },
            ).flow
                .map { data -> data.map { it.toModel() } }
                .onStart { savedListReaders.incrementAndGet() }
                .onCompletion { savedListReaders.decrementAndGet() }

        @OptIn(ExperimentalPagingApi::class)
        internal fun savedFeedMediator() =
            FeedRemoteMediator(
                api,
                feedDao,
                reporter,
                clock::millis,
                onTotal = { total.value = it },
                onFreshness = { _freshness.value = it },
                onHeadSaved = ::headSaved,
                headLock = headLock,
                clears = { clears },
            )

        override suspend fun clearCache() =
            headLock.withLock {
                clears++
                waitingPage = null
                newKeys.value = emptySet()
                total.value = null
                answered.value = null
                _freshness.value = FeedFreshness.Live
                // Each on its own, so that one that fails does not leave the other's rows behind.
                delete(storyDao::deleteAll)
                delete(feedDao::clear)
            }

        /** A failure is reported, not thrown: sign-out goes on, and the next start that is signed out tries again. */
        private suspend fun delete(rows: suspend () -> Unit) {
            try {
                rows()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reporter.recordCacheFailure("cache-clear", e)
            }
        }

        private fun networkFeed(
            query: FeedQuery,
            onTotal: (Int) -> Unit,
        ): Flow<PagingData<StoryCard>> =
            Pager(
                config = config,
                pagingSourceFactory = { FeedPagingSource(api, query, reporter, clock, onTotal) },
            ).flow

        override suspend fun search(
            text: String,
            limit: Int,
        ): Outcome<CardSample> =
            reporter.outcome("search", { api.feedCards(FeedQuery(text = text), null, null, limit, offset = 0) }) { page ->
                CardSample(page.items.map { it.toModel() }, page.count)
            }

        override suspend fun sections(): Outcome<List<Section>> =
            reporter.outcome("sections", { api.getSections() }) { dto -> dto.items.map { it.toModel() } }

        /** The first page has just been saved, so it is current and nothing is waiting. */
        private fun headSaved() {
            answered.value = clock.instant()
            _freshness.value = FeedFreshness.Live
            waitingPage = null
            newKeys.value = emptySet()
        }

        override suspend fun restore() {
            if (answered.value != null) return
            val saved = feedDao.remoteKeys(FEED_KEY) ?: return
            // A time ahead of the clock would read as live for as long as the gap; leave it unknown.
            if (saved.lastRefreshedAt <= clock.millis()) answered.compareAndSet(null, Instant.ofEpochMilli(saved.lastRefreshedAt))
        }

        // Every write of the cache is made under [headLock], here and in the mediator, with [clears] read again inside it.
        // Locked only to sort the answer, so a slow request never makes [show] wait for it.
        override suspend fun check(): HeadCheck {
            val asked = clears
            var retryAfter: Duration? = null
            val result =
                apiCall {
                    try {
                        api.getFeed(limit = PAGE_SIZE, offset = 0)
                    } catch (e: HttpException) {
                        retryAfter = e.response()?.headers()?.get("Retry-After")?.let(::retryAfter)
                        throw e
                    }
                }
            return when (result) {
                is NetworkResult.Failure -> HeadCheck.Failed(retryAfter)
                is NetworkResult.Success -> HeadCheck.Answered(foundMore = headLock.withLock { asked == clears && look(result.value) })
            }
        }

        /** Sorts [page] into what is saved and what is not. True when a story turned up that was not waiting already. */
        private suspend fun look(page: PageDto<StoryCardDto>): Boolean {
            val saved = savedKeys()
            var found = false
            if (saved.isEmpty()) {
                // Nothing on screen to move: the page is the list.
                if (page.items.isNotEmpty()) {
                    replaceHead(page)
                    total.compareAndSet(null, page.count)
                }
                waitingPage = null
                newKeys.value = emptySet()
            } else {
                // Unsaved rows after the last saved one are the next page sliding into view, not news.
                val lastSaved = page.items.indexOfLast { it.activityKey in saved }
                val head = if (lastSaved < 0) page.items else page.items.take(lastSaved)
                val fresh = head.mapTo(LinkedHashSet()) { it.activityKey }.apply { removeAll(saved) }
                found = !newKeys.value.containsAll(fresh)
                newKeys.value = (fresh + newKeys.value) - saved
                waitingPage = page.takeIf { newKeys.value.isNotEmpty() }
                // Nothing new: the saved copy is as current as this answer.
                if (waitingPage == null) feedDao.remoteKeys(FEED_KEY)?.let { feedDao.insertKeys(it.copy(lastRefreshedAt = clock.millis())) }
            }
            answered.value = clock.instant()
            _freshness.value = FeedFreshness.Live
            return found
        }

        override suspend fun show() =
            headLock.withLock {
                val page = waitingPage ?: return@withLock
                val saved = savedKeys()
                val keys = feedDao.remoteKeys(FEED_KEY)
                if (keys == null || page.items.none { it.activityKey in saved }) {
                    // Too much has arrived to join up with what is saved, so start again from the top.
                    replaceHead(page)
                } else {
                    val fresh = page.items.filter { it.activityKey in newKeys.value && it.activityKey !in saved }
                    if (fresh.isNotEmpty()) {
                        val top = feedDao.head(1).first().position - fresh.size
                        val stamp = clock.millis()
                        val rows = fresh.mapIndexed { i, dto -> dto.toEntity(position = top + i, cachedAt = stamp) }
                        // The server's offsets moved down by as many as arrived, and the saved rows are its first ones.
                        val next = keys.nextOffset?.let { nextOffset(saved.size, fresh.size, hasNext = true) }
                        feedDao.append(rows, RemoteKeysEntity(FEED_KEY, next, page.count, lastRefreshedAt = stamp))
                    }
                }
                total.value = page.count
                waitingPage = null
                newKeys.value = emptySet()
            }

        private suspend fun savedKeys(): Set<String> = feedDao.head(Int.MAX_VALUE).mapTo(HashSet()) { it.activityKey }

        private suspend fun replaceHead(page: PageDto<StoryCardDto>) {
            val stamp = clock.millis()
            val next = if (page.hasNext && page.items.isNotEmpty()) page.items.size else null
            val rows = page.items.mapIndexed { i, dto -> dto.toEntity(position = i, cachedAt = stamp) }
            feedDao.replaceAll(rows, RemoteKeysEntity(FEED_KEY, next, page.count, lastRefreshedAt = stamp))
        }

        /** Seconds, or an HTTP date, and never longer than [LONGEST_SERVER_WAIT]. */
        private fun retryAfter(header: String): Duration? {
            val wait =
                header.trim().toLongOrNull()?.let(Duration::ofSeconds)
                    ?: runCatching {
                        Duration.between(clock.instant(), ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant())
                    }.getOrNull()
            return wait?.coerceIn(Duration.ZERO, LONGEST_SERVER_WAIT)
        }

        override suspend fun widgetHead(limit: Int): List<StoryCard>? {
            val asked = clears
            return when (val result = apiCall { api.getFeedExpanded(limit = PAGE_SIZE, offset = 0) }) {
                is NetworkResult.Failure -> null
                is NetworkResult.Success -> {
                    val page = result.value
                    headLock.withLock {
                        if (asked != clears) return null
                        // An open list changes only when its reader asks, so it is left to the live check, which holds what is
                        // new behind the pill. Asked after the fetch, so a list opened meanwhile counts. An empty one has no
                        // rows to move.
                        val beingRead = savedListReaders.get() > 0 && feedDao.count() > 0
                        // The same write as the mediator's REFRESH, so the app finds a fresh copy when it next opens. The
                        // total belongs to the list on screen, which reads it from the saved copy itself.
                        if (!beingRead) {
                            replaceHead(page.withItems(page.items.map { it.toCardDto() }))
                            headSaved()
                        }
                    }
                    shownWithoutUnlock(page.items).take(limit).map { it.toCardDto().toModel() }
                }
            }
        }

        override suspend fun story(key: String): Outcome<Story> {
            val asked = clears
            return when (val result = apiCall { api.getStory(key) }) {
                is NetworkResult.Success -> {
                    cacheStory(result.value, asked)
                    Outcome.Success(result.value.toModel())
                }
                is NetworkResult.Failure -> {
                    // Only "cannot reach the server" falls back to the cache; a 404 or a 5xx is the server's answer.
                    val cached = if (result.error == NetworkError.NoConnection) cachedStory(key) else null
                    cached?.let { Outcome.Success(it) } ?: Outcome.Failure(reporter.convert(result.error, "story"))
                }
            }
        }

        /**
         * Best effort: a full disk or a closed database must not turn a good response into a failed load. The story is
         * sealed first, whatever its marking, and one that cannot be sealed is not saved.
         */
        private suspend fun cacheStory(
            dto: StoryDto,
            asked: Int,
        ) {
            try {
                // Off the caller's thread: the key lives in the Keystore, and each use of it is a call to another process.
                val sealed =
                    withContext(compute) {
                        secretBox.seal(ThreatWatchJson.encodeToString(StoryDto.serializer(), dto), storyPurpose(dto.activityKey))
                    }
                val row = StoryDetailEntity(dto.activityKey, sealed, System.currentTimeMillis())
                headLock.withLock { if (asked == clears) storyDao.upsert(row) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reporter.recordCacheFailure("story-cache-write", e)
            }
        }

        private suspend fun cachedStory(key: String): Story? =
            try {
                storyDao.get(key)?.let { row ->
                    withContext(compute) {
                        // Null for a row saved before stories were sealed, or whose key is gone: a miss, like any other.
                        secretBox.open(row.json, storyPurpose(key))?.let { ThreatWatchJson.decodeFromString(StoryDto.serializer(), it).toModel() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // An unreadable row (e.g. written by a build with a different DTO) is a miss, not a crash.
                reporter.recordCacheFailure("story-cache-read", e)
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

            /** Bound into the sealed row, so one story's row does not open under another's key. */
            fun storyPurpose(key: String) = "story:$key"
        }
    }

/** Only the plain feed is cached: no section, no search text, no filters. */
internal val FeedQuery.isCacheable: Boolean get() = sectionKey == null && text.isBlank() && filters.isEmpty

/** The widget shows without unlock, so only what may be passed to anyone goes on it. */
fun shownWithoutUnlock(stories: List<StoryDto>): List<StoryDto> = stories.filter { tlpSharing(Tlp.parse(it.tlp)) == TlpSharing.Open }
