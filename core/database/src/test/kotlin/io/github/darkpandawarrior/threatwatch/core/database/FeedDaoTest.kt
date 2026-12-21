package io.github.darkpandawarrior.threatwatch.core.database

import androidx.paging.PagingSource
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedDaoTest {
    private lateinit var db: ThreatWatchDatabase
    private val feed get() = db.feedDao()

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ThreatWatchDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun close() = db.close()

    private fun card(position: Int) =
        StoryCardEntity("k$position", "Title $position", "glance", 1_000L, "Ransomware", 3, position, cachedAt = 5L)

    private suspend fun pageKeys(): List<String> {
        val page =
            feed.pagingSource().load(PagingSource.LoadParams.Refresh(key = null, loadSize = 100, placeholdersEnabled = false))
                as PagingSource.LoadResult.Page
        return page.data.map { it.activityKey }
    }

    @Test
    fun `rows come back in server position order, not insert order`() = runTest {
        feed.append(listOf(card(2), card(0), card(1)), RemoteKeysEntity(FEED_KEY, 3, total = 50, lastRefreshedAt = 10L))
        assertEquals(listOf("k0", "k1", "k2"), pageKeys())
    }

    @Test
    fun `replaceAll clears old rows and keys and writes the new ones together`() = runTest {
        feed.append((0..4).map(::card), RemoteKeysEntity(FEED_KEY, 5, total = 50, lastRefreshedAt = 10L))
        feed.replaceAll(listOf(card(0).copy(title = "fresh")), RemoteKeysEntity(FEED_KEY, null, total = 50, lastRefreshedAt = 99L))
        assertEquals(listOf("k0"), pageKeys())
        assertEquals(1, feed.count())
        assertEquals(RemoteKeysEntity(FEED_KEY, null, total = 50, lastRefreshedAt = 99L), feed.remoteKeys(FEED_KEY))
    }

    @Test
    fun `append adds a page and moves the resume key`() = runTest {
        feed.append((0..1).map(::card), RemoteKeysEntity(FEED_KEY, 2, total = 50, lastRefreshedAt = 10L))
        feed.append((2..3).map(::card), RemoteKeysEntity(FEED_KEY, 4, total = 50, lastRefreshedAt = 10L))
        assertEquals(4, feed.count())
        assertEquals(4, feed.remoteKeys(FEED_KEY)?.nextOffset)
    }

    @Test
    fun `a null nextOffset round trips, it means the end was reached`() = runTest {
        feed.append(listOf(card(0)), RemoteKeysEntity(FEED_KEY, null, total = 50, lastRefreshedAt = 10L))
        assertNull(feed.remoteKeys(FEED_KEY)?.nextOffset)
    }

    @Test
    fun `clear empties rows and keys`() = runTest {
        feed.append(listOf(card(0)), RemoteKeysEntity(FEED_KEY, 1, total = 50, lastRefreshedAt = 10L))
        feed.clear()
        assertEquals(0, feed.count())
        assertNull(feed.remoteKeys(FEED_KEY))
    }

    @Test
    fun `story detail is upserted by key`() = runTest {
        val dao = db.storyDetailDao()
        assertNull(dao.get("a"))
        dao.upsert(StoryDetailEntity("a", "{\"v\":1}", 1L))
        dao.upsert(StoryDetailEntity("a", "{\"v\":2}", 2L))
        assertEquals("{\"v\":2}", dao.get("a")?.json)
    }
}
