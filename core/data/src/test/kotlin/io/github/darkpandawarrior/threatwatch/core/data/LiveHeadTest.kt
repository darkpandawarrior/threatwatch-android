package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.live.HeadCheck
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.FeedDao
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryCardEntity
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a live check does to the saved feed: nothing until the reader is shown the new stories. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveHeadTest {
    private lateinit var db: ThreatWatchDatabase
    private lateinit var repo: NewsRepositoryImpl
    private val api = FakeThreatWatchApi((1..45).map { cardDto(it) })
    private val now = Instant.parse("2026-12-22T10:00:00Z")

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repo = NewsRepositoryImpl(api, RecordingErrorReporter(), db.feedDao(), db.storyDetailDao(), Clock.fixed(now, ZoneOffset.UTC), SecretBox.Plain, Dispatchers.Unconfined)
    }

    @After
    fun close() = db.close()

    private suspend fun saved() = db.feedDao().head(1_000).map { it.activityKey }

    private fun publish(vararg numbers: Int) {
        api.stories = numbers.map { cardDto(it) } + api.stories
    }

    /** The saved feed, stopped just before [NewsRepositoryImpl.show] writes to it. */
    private class HeldDao(private val real: FeedDao) : FeedDao() {
        val reached = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        override fun pagingSource() = real.pagingSource()

        override suspend fun head(limit: Int) = real.head(limit)

        override suspend fun count() = real.count()

        override suspend fun remoteKeys(id: String) = real.remoteKeys(id)

        override fun refreshedAt(id: String) = real.refreshedAt(id)

        override suspend fun insertCards(cards: List<StoryCardEntity>) = real.insertCards(cards)

        override suspend fun insertKeys(keys: RemoteKeysEntity) = real.insertKeys(keys)

        override suspend fun deleteCards() = real.deleteCards()

        override suspend fun deleteKeys() = real.deleteKeys()

        override suspend fun replaceAll(
            cards: List<StoryCardEntity>,
            keys: RemoteKeysEntity,
        ) = real.replaceAll(cards, keys)

        override suspend fun append(
            cards: List<StoryCardEntity>,
            keys: RemoteKeysEntity,
        ) {
            reached.complete(Unit)
            release.await()
            real.append(cards, keys)
        }
    }

    @Test
    fun `a refresh that lands while new stories are being shown waits for them`() =
        runBlocking {
            val dao = HeldDao(db.feedDao())
            val held = NewsRepositoryImpl(api, RecordingErrorReporter(), dao, db.storyDetailDao(), Clock.fixed(now, ZoneOffset.UTC), SecretBox.Plain, Dispatchers.Unconfined)
            held.check()
            publish(101)
            held.check()
            val showing = launch { held.show() }
            dao.reached.await()

            publish(102)
            val refreshing = launch { held.widgetHead(3) }
            withTimeoutOrNull(500) { refreshing.join() }
            dao.release.complete(Unit)
            showing.join()
            refreshing.join()

            assertEquals(listOf("story-102", "story-101") + (1..18).map { "story-$it" }, saved())
        }

    @Test
    fun `a check finds new stories without touching the saved feed`() = runTest {
        repo.check()
        publish(101, 100)

        val result = repo.check()

        assertEquals(HeadCheck.Answered(foundMore = true), result)
        assertEquals(setOf("story-101", "story-100"), repo.waiting.value)
        assertEquals((1..20).map { "story-$it" }, saved())
        assertEquals(now, repo.answeredAt.value)
        assertEquals(HeadCheck.Answered(foundMore = false), repo.check(), "the same two are not found again")
    }

    @Test
    fun `showing puts them on top, keeps what was loaded, and resumes paging after it`() = runTest {
        repo.check()
        publish(101, 100)
        repo.check()

        repo.show()

        assertEquals(listOf("story-101", "story-100") + (1..20).map { "story-$it" }, saved())
        assertEquals(emptySet<String>(), repo.waiting.value)
        val keys = db.feedDao().remoteKeys(FEED_KEY)!!
        assertEquals(22, keys.nextOffset)
        assertEquals(47, keys.total)
        assertEquals(47, repo.feedTotal.value)

        publish(102)
        repo.check()
        repo.show()
        assertEquals("story-102", saved().first())
        assertEquals(23, saved().toSet().size)
    }

    @Test
    fun `showing on top of a very deep list does not resume past the last offset the API takes`() = runTest {
        // The last page that could be asked for is the next one.
        db.feedDao().replaceAll(
            (1..10_000).map { cardDto(it).toEntity(position = it, cachedAt = 0) },
            RemoteKeysEntity(FEED_KEY, nextOffset = 10_000, total = 12_000, lastRefreshedAt = now.toEpochMilli()),
        )
        publish(20_001)
        repo.check()

        repo.show()

        assertEquals(10_001, db.feedDao().count())
        assertNull(db.feedDao().remoteKeys(FEED_KEY)!!.nextOffset, "an offset past 10000 is refused however often it is retried")
    }

    @Test
    fun `after a long absence with no overlap the saved feed is replaced, not left with a hole`() = runTest {
        repo.check()
        publish(*(100..129).toList().toIntArray())
        repo.check()

        repo.show()

        assertEquals((100..119).map { "story-$it" }, saved())
        assertEquals(20, db.feedDao().remoteKeys(FEED_KEY)!!.nextOffset)
    }

    @Test
    fun `an answer without news marks the saved copy current and clears the offline state`() = runTest {
        repo.check()
        db.feedDao().insertKeys(db.feedDao().remoteKeys(FEED_KEY)!!.copy(lastRefreshedAt = 1))

        repo.check()

        assertEquals(now.toEpochMilli(), db.feedDao().remoteKeys(FEED_KEY)!!.lastRefreshedAt)
        assertEquals(FeedFreshness.Live, repo.freshness.value)
    }

    @Test
    fun `the time of the last answer survives the process in the saved copy`() = runTest {
        repo.check()
        val next = NewsRepositoryImpl(api, RecordingErrorReporter(), db.feedDao(), db.storyDetailDao(), Clock.fixed(now, ZoneOffset.UTC), SecretBox.Plain, Dispatchers.Unconfined)
        assertNull(next.answeredAt.value)

        next.restore()

        assertEquals(now, next.answeredAt.value)
    }

    @Test
    fun `a failure carries the server's Retry-After and changes nothing`() = runTest {
        repo.check()
        val raw =
            okhttp3.Response.Builder()
                .request(Request.Builder().url("http://localhost/").build())
                .protocol(Protocol.HTTP_1_1)
                .code(429)
                .message("slow down")
                .header("Retry-After", "120")
                .build()
        api.failure = HttpException(Response.error<Any>("".toResponseBody(), raw))

        assertEquals(HeadCheck.Failed(Duration.ofSeconds(120)), repo.check())

        api.failure = IOException("down")
        assertEquals(HeadCheck.Failed(null), repo.check())
        assertEquals(20, saved().size)
    }

    @Test
    fun `the widget's refresh after an offline start marks the saved feed live again`() = runTest {
        repo.check()
        // Old enough that opening the feed asks the server, which cannot be reached.
        db.feedDao().insertKeys(db.feedDao().remoteKeys(FEED_KEY)!!.copy(lastRefreshedAt = 1))
        api.failure = IOException("down")
        val presenter =
            object : PagingDataPresenter<StoryCard>(Dispatchers.Unconfined) {
                override suspend fun presentPagingDataEvent(event: PagingDataEvent<StoryCard>) = Unit
            }
        val reading = launch { repo.feed(FeedQuery()).collectLatest(presenter::collectFrom) }
        repo.freshness.first { it is FeedFreshness.Offline }
        reading.cancel()
        reading.join()

        api.failure = null
        repo.widgetHead(3)

        assertEquals(FeedFreshness.Live, repo.freshness.value)
    }

    @Test
    fun `the widget's refresh changes nothing under an open list, first page included`() = runTest {
        repo.check()
        val reading = launch { repo.feed(FeedQuery()).collect {} }
        advanceUntilIdle()
        publish(101)
        repo.check()

        assertEquals(listOf("story-101", "story-1", "story-2"), repo.widgetHead(3)?.map { it.activityKey })

        assertEquals((1..20).map { "story-$it" }, saved(), "rows stay where the reader has them")
        assertEquals(setOf("story-101"), repo.waiting.value, "and the pill stays")
        reading.cancel()
    }
}
