package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.RemoteMediator.InitializeAction
import androidx.paging.RemoteMediator.MediatorResult
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryCardEntity
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalPagingApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedRemoteMediatorTest {
    private lateinit var db: ThreatWatchDatabase
    private val api = FakeThreatWatchApi((1..45).map { cardDto(it) })
    private val reporter = RecordingErrorReporter()
    private var clock = T0
    private var total: Int? = null
    private var freshness: FeedFreshness = FeedFreshness.Live

    @Before
    fun open() {
        db = inMemoryDatabase()
    }

    @After
    fun close() = db.close()

    private fun mediator() =
        FeedRemoteMediator(api, db.feedDao(), reporter, now = { clock }, onTotal = { total = it }, onFreshness = { freshness = it })

    /** `MediatorResult.Success` has no `equals`, so compare its flag. */
    private fun ended(result: MediatorResult): Boolean = (result as MediatorResult.Success).endOfPaginationReached

    private val state = PagingState<Int, StoryCardEntity>(emptyList(), null, PagingConfig(pageSize = 20), 0)

    private suspend fun cachedKeys(): List<String> {
        val page =
            db.feedDao().pagingSource().load(PagingSource.LoadParams.Refresh(null, 200, false)) as PagingSource.LoadResult.Page
        return page.data.map { it.activityKey }
    }

    @Test
    fun `a refresh and a next page both wait for the lock on the saved feed`() =
        runBlocking {
            val lock = Mutex()
            val mediator = FeedRemoteMediator(api, db.feedDao(), reporter, now = { clock }, onTotal = {}, onFreshness = {}, headLock = lock)
            for ((type, rows) in listOf(LoadType.REFRESH to 20, LoadType.APPEND to 40)) {
                val before = db.feedDao().count()
                lock.lock()
                val loading = async { mediator.load(type, state) }
                assertNull(withTimeoutOrNull(500) { loading.await() }, "$type did not wait")
                assertEquals(before, db.feedDao().count())
                lock.unlock()
                loading.await()
                assertEquals(rows, db.feedDao().count())
            }
        }

    @Test
    fun `a next page asked for before the list was replaced leaves no stories out`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        var replaced = false
        api.afterFeed = { offset ->
            if (offset == 20 && !replaced) {
                replaced = true
                api.stories = (101..103).map { cardDto(it) } + api.stories
                mediator().load(LoadType.REFRESH, state)
            }
        }

        mediator().load(LoadType.APPEND, state)

        assertEquals((101..103).map { "story-$it" } + (1..37).map { "story-$it" }, cachedKeys())
        assertEquals(40, db.feedDao().remoteKeys(FEED_KEY)!!.nextOffset)
    }

    @Test
    fun `refresh writes the first page with positions, keys and the server total`() = runTest {
        val result = mediator().load(LoadType.REFRESH, state)
        assertEquals(false, ended(result))
        assertEquals((1..20).map { "story-$it" }, cachedKeys())
        val keys = db.feedDao().remoteKeys(FEED_KEY)!!
        assertEquals(20, keys.nextOffset)
        assertEquals(T0, keys.lastRefreshedAt)
        assertEquals(45, total)
        assertEquals(FeedFreshness.Live, freshness)
        assertEquals(0, api.feedCalls.single().offset)
    }

    @Test
    fun `refresh replaces what was cached instead of merging into it`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        mediator().load(LoadType.APPEND, state)
        assertEquals(40, db.feedDao().count())

        api.stories = (101..110).map { cardDto(it) }
        clock = T0 + 1_000
        assertEquals(true, ended(mediator().load(LoadType.REFRESH, state)))
        assertEquals((101..110).map { "story-$it" }, cachedKeys())
        assertEquals(T0 + 1_000, db.feedDao().remoteKeys(FEED_KEY)!!.lastRefreshedAt)
    }

    @Test
    fun `append resumes at the stored offset and does not move the freshness clock`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        clock = T0 + 60_000
        val result = mediator().load(LoadType.APPEND, state)
        assertEquals(false, ended(result))
        assertEquals(20, api.feedCalls.last().offset)
        assertEquals((1..40).map { "story-$it" }, cachedKeys())
        val keys = db.feedDao().remoteKeys(FEED_KEY)!!
        assertEquals(40, keys.nextOffset)
        assertEquals("freshness is the last REFRESH, not the last append", T0, keys.lastRefreshedAt)
    }

    @Test
    fun `the saved feed stops before an offset the server refuses`() = runTest {
        api.stories = (1..10_100).map { cardDto(it) }
        db.feedDao().replaceAll(emptyList(), RemoteKeysEntity(FEED_KEY, nextOffset = 9_990, total = 10_100, lastRefreshedAt = T0))

        assertEquals(true, ended(mediator().load(LoadType.APPEND, state)))

        assertNull(db.feedDao().remoteKeys(FEED_KEY)!!.nextOffset)
    }

    @Test
    fun `the last page ends pagination and later appends make no network call`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        mediator().load(LoadType.APPEND, state)
        val last = mediator().load(LoadType.APPEND, state)
        assertEquals(true, ended(last))
        assertEquals(45, db.feedDao().count())
        assertNull(db.feedDao().remoteKeys(FEED_KEY)!!.nextOffset)

        val calls = api.feedCalls.size
        assertEquals(true, ended(mediator().load(LoadType.APPEND, state)))
        assertEquals("the end is remembered, not re-asked", calls, api.feedCalls.size)
    }

    @Test
    fun `an append before any refresh, and a prepend, end without asking the server`() = runTest {
        assertEquals(true, ended(mediator().load(LoadType.APPEND, state)))
        assertEquals(true, ended(mediator().load(LoadType.PREPEND, state)))
        assertTrue(api.feedCalls.isEmpty())
    }

    @Test
    fun `an empty feed ends pagination`() = runTest {
        api.stories = emptyList()
        assertEquals(true, ended(mediator().load(LoadType.REFRESH, state)))
        assertEquals(0, db.feedDao().count())
    }

    @Test
    fun `refresh failing with no connection keeps the cache and reports offline with its time and count`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        mediator().load(LoadType.APPEND, state)
        total = null
        api.failure = IOException("down")
        clock = T0 + TimeUnit.HOURS.toMillis(2)

        val result = mediator().load(LoadType.REFRESH, state) as MediatorResult.Error
        assertEquals(DataError.Network.NoConnection, result.throwable.toDataError())
        assertEquals("rows survive a failed refresh", 40, db.feedDao().count())
        assertEquals(FeedFreshness.Offline(Instant.ofEpochMilli(T0)), freshness)
        assertEquals("the header counts what is cached", 40, total)
        assertTrue("offline is not worth a non-fatal", reporter.recorded.isEmpty())
    }

    @Test
    fun `offline with an empty cache is a plain error, there is nothing to call a saved copy`() = runTest {
        api.failure = IOException("down")
        assertTrue(mediator().load(LoadType.REFRESH, state) is MediatorResult.Error)
        assertEquals(FeedFreshness.Live, freshness)
        assertNull(total)
    }

    @Test
    fun `a server error leaves the cache and the live flag alone and is reported`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        api.failure = HttpException(Response.error<Any>(503, "".toResponseBody()))
        val result = mediator().load(LoadType.REFRESH, state) as MediatorResult.Error
        assertEquals(DataError.Network.Server(503), result.throwable.toDataError())
        assertEquals(20, db.feedDao().count())
        assertEquals(FeedFreshness.Live, freshness)
        assertEquals("feed", reporter.recorded.single().second["endpoint"])
    }

    @Test
    fun `a good refresh after being offline flips the feed back to live`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        api.failure = IOException("down")
        mediator().load(LoadType.REFRESH, state)
        assertTrue(freshness is FeedFreshness.Offline)
        api.failure = null
        mediator().load(LoadType.REFRESH, state)
        assertEquals(FeedFreshness.Live, freshness)
    }

    @Test
    fun `initialize launches a refresh when nothing is cached`() = runTest {
        assertEquals(InitializeAction.LAUNCH_INITIAL_REFRESH, mediator().initialize())
    }

    @Test
    fun `initialize skips the refresh under 15 minutes and refreshes at or over it`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        total = null

        clock = T0 + TimeUnit.MINUTES.toMillis(14) + 59_000
        assertEquals(InitializeAction.SKIP_INITIAL_REFRESH, mediator().initialize())
        assertEquals("a skipped refresh still gives the header its count", 45, total)

        clock = T0 + TimeUnit.MINUTES.toMillis(15)
        assertEquals(InitializeAction.LAUNCH_INITIAL_REFRESH, mediator().initialize())
    }

    @Test
    fun `a cache stamped in the future is not trusted as fresh`() = runTest {
        mediator().load(LoadType.REFRESH, state)
        clock = T0 - 1
        assertEquals(InitializeAction.LAUNCH_INITIAL_REFRESH, mediator().initialize())
    }

    private companion object {
        const val T0 = 1_766_000_000_000L
    }
}
