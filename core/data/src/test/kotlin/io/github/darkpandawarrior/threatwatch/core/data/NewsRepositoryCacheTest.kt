package io.github.darkpandawarrior.threatwatch.core.data

import javax.crypto.KeyGenerator
import io.github.darkpandawarrior.threatwatch.core.security.AesGcmSecretBox
import androidx.paging.PagingDataEvent
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import androidx.paging.PagingDataPresenter
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailDao
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailEntity
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewsRepositoryCacheTest {
    private lateinit var db: ThreatWatchDatabase
    private lateinit var repo: NewsRepositoryImpl
    private val api = FakeThreatWatchApi().apply { story = storyDto("a") }
    private val reporter = RecordingErrorReporter()

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repo = NewsRepositoryImpl(api, reporter, db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)
    }

    @After
    fun close() = db.close()

    private fun storyDto(key: String) =
        StoryDto(activityKey = key, title = "Title $key", sectionLabel = "Ransomware", publishedTs = "2026-12-20T10:00:00Z", cves = listOf("CVE-2026-0001"), summary = "S")

    @Test
    fun `repository returns outcomes and never throws`() = runTest {
        api.sections = listOf(SectionDto("ransomware", "Ransomware"))
        assertEquals("Ransomware", (repo.sections() as Outcome.Success).value.single().label)

        api.failure = HttpException(Response.error<Any>(404, "".toResponseBody()))
        assertEquals(Outcome.Failure(DataError.NotFound), repo.story("missing"))
    }

    @Test
    fun `a loaded story is written through and served from the cache when offline`() = runTest {
        val online = repo.story("a") as Outcome.Success
        api.failure = IOException("down")
        val offline = repo.story("a") as Outcome.Success
        assertEquals(online.value, offline.value)
        assertEquals(listOf("CVE-2026-0001"), offline.value.cves)
    }

    @Test
    fun `offline with nothing cached is still a NoConnection failure`() = runTest {
        api.failure = IOException("down")
        assertEquals(Outcome.Failure(DataError.Network.NoConnection), repo.story("never-opened"))
    }

    @Test
    fun `a server answer is never papered over with the cache`() = runTest {
        repo.story("a")
        api.failure = HttpException(Response.error<Any>(404, "".toResponseBody()))
        assertEquals(Outcome.Failure(DataError.NotFound), repo.story("a"))
        api.failure = HttpException(Response.error<Any>(503, "".toResponseBody()))
        assertEquals(Outcome.Failure(DataError.Network.Server(503)), repo.story("a"))
    }

    @Test
    fun `a fresh load replaces the cached copy`() = runTest {
        repo.story("a")
        api.story = storyDto("a").copy(title = "Updated")
        repo.story("a")
        api.failure = IOException("down")
        assertEquals("Updated", (repo.story("a") as Outcome.Success).value.title)
    }

    @Test
    fun `an unreadable cached row is a miss, not a crash`() = runTest {
        db.storyDetailDao().upsert(StoryDetailEntity("a", "not json", 1L))
        api.failure = IOException("down")
        assertEquals(Outcome.Failure(DataError.Network.NoConnection), repo.story("a"))
        assertEquals("story-cache-read", reporter.recorded.single().second["endpoint"])
    }

    @Test
    fun `an unreadable TLP RED story sends none of its text to the crash sink`() = runTest {
        val sink = RecordingCrashSink()
        val guarded = NewsRepositoryImpl(api, AllowListedErrorReporter(sink), db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)
        api.story = storyDto("a").copy(tlp = "Red", summary = "ZEBRA-SECRET victim list")
        guarded.story("a")
        // A row the decoder rejects right at the restricted text, which is what its message quotes.
        val json = db.storyDetailDao().get("a")!!.json
        db.storyDetailDao().upsert(StoryDetailEntity("a", json.replace("\"ZEBRA-SECRET victim list\"", "ZEBRA-SECRET"), 1L))

        api.failure = IOException("down")
        assertEquals(Outcome.Failure(DataError.Network.NoConnection), guarded.story("a"))

        assertEquals("story-cache-read", sink.keys["endpoint"])
        assertEquals(1, sink.recorded.size)
        assertFalse(sink.everything(), "ZEBRA" in sink.everything())
    }

    @Test
    fun `a failed cache write sends none of the story to the crash sink`() = runTest {
        val sink = RecordingCrashSink()
        val failing =
            object : StoryDetailDao by db.storyDetailDao() {
                override suspend fun upsert(detail: StoryDetailEntity) = throw IllegalStateException("could not bind ${detail.json}")
            }
        api.story = storyDto("a").copy(tlp = "Red", summary = "ZEBRA-SECRET victim list")
        NewsRepositoryImpl(api, AllowListedErrorReporter(sink), db.feedDao(), failing, Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined).story("a")

        assertEquals("story-cache-write", sink.keys["endpoint"])
        assertEquals(1, sink.recorded.size)
        assertFalse(sink.everything(), "ZEBRA" in sink.everything())
    }

    @Test
    fun `only the plain feed is cached, sections and search stay on the network`() {
        assertTrue(FeedQuery().isCacheable)
        assertTrue(FeedQuery(text = "   ").isCacheable)
        assertFalse(FeedQuery(sectionKey = "ransomware").isCacheable)
        assertFalse(FeedQuery(text = "qilin").isCacheable)
    }

    @Test
    fun `any filter skips the cache, which only holds the whole feed`() {
        listOf(
            FeedFilters(ransomware = false),
            FeedFilters(tlp = setOf(Tlp.Red)),
            FeedFilters(confidence = setOf(Confidence.High)),
            FeedFilters(published = PublishedRange.Within(Duration.ofHours(24))),
            FeedFilters(entities = SubscriptionFilters().with(FilterField.Vendors, listOf("Fortinet"))),
            FeedFilters(cves = listOf("CVE-2026-0001")),
        ).forEach { assertFalse("$it", FeedQuery(filters = it).isCacheable) }
        assertTrue(FeedQuery(filters = FeedFilters()).isCacheable)
    }

    @Test
    fun `a list with its own total leaves the feed's total alone, even unfiltered`() = runTest {
        api.stories = (0 until 3).map(::cardDto)
        val presenter =
            object : PagingDataPresenter<StoryCard>(Dispatchers.Unconfined) {
                override suspend fun presentPagingDataEvent(event: PagingDataEvent<StoryCard>) = Unit
            }
        listOf(FeedQuery(), FeedQuery(sectionKey = "ransomware")).forEach { query ->
            var own: Int? = null
            val collecting = launch { repo.feed(query) { own = it }.collectLatest(presenter::collectFrom) }
            advanceUntilIdle()
            collecting.cancel()

            assertEquals("$query", 3, own)
            assertEquals("$query", null, repo.feedTotal.value)
        }
        val collecting = launch { repo.feed(FeedQuery(sectionKey = "ransomware")).collectLatest(presenter::collectFrom) }
        advanceUntilIdle()
        collecting.cancel()
        assertEquals("without a callback the shared total is the list's", 3, repo.feedTotal.value)
    }

    @Test
    fun `the widget gets the first stories in order and the saved copy is filled`() = runTest {
        api.stories = (0 until 5).map(::cardDto)
        assertEquals(listOf("story-0", "story-1", "story-2"), repo.widgetHead(3)?.map { it.activityKey })
        assertEquals(5, db.feedDao().count())
    }

    @Test
    fun `the widget gets only stories marked CLEAR or GREEN`() = runTest {
        api.stories = (0 until 8).map(::cardDto)
        api.tlps.putAll(
            mapOf(
                "story-0" to "Red",
                "story-1" to "Amber",
                "story-2" to "Amber+Strict",
                "story-3" to null,
                "story-4" to "Purple",
                "story-5" to "Green",
            ),
        )
        assertEquals(listOf("story-5", "story-6", "story-7"), repo.widgetHead(3)?.map { it.activityKey })
    }

    @Test
    fun `the widget's refresh says when the server cannot be reached`() = runTest {
        api.failure = IOException("down")
        assertEquals(null, repo.widgetHead(3))
    }

    @Test
    fun `the widget's refresh leaves the feed's total alone`() = runTest {
        api.stories = (0 until 5).map(::cardDto)
        repo.widgetHead(3)
        assertEquals(null, repo.feedTotal.value)
    }

    @Test
    fun `the widget's refresh does not replace a list that is open`() = runTest {
        api.stories = (0 until 40).map(::cardDto)
        // A fresh copy two pages deep, so opening the feed fetches nothing.
        db.feedDao().replaceAll(
            (0 until 40).map { cardDto(it).toEntity(position = it, cachedAt = 0) },
            RemoteKeysEntity(FEED_KEY, nextOffset = null, total = 40, lastRefreshedAt = System.currentTimeMillis()),
        )
        val reading = launch { repo.feed(FeedQuery()).collect {} }
        advanceUntilIdle()

        // The feed's ViewModel keeps the list open with the app in the background, so this can last for days. The widget
        // still gets what the server has now.
        api.stories = listOf(cardDto(100)) + api.stories
        assertEquals(listOf("story-100", "story-0", "story-1"), repo.widgetHead(3)?.map { it.activityKey })
        assertEquals(40, db.feedDao().count())

        reading.cancel()
        advanceUntilIdle()
        repo.widgetHead(3)
        assertEquals("with nobody reading, the copy is replaced", 20, db.feedDao().count())
    }

    private fun sealing(box: SecretBox) =
        NewsRepositoryImpl(api, reporter, db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), box, Dispatchers.Unconfined)

    private fun aesBox(): SecretBox {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return AesGcmSecretBox { key }
    }

    @Test
    fun `a saved story holds none of its text on disk and still opens offline`() = runTest {
        val sealed = sealing(aesBox())
        val opened = (sealed.story("a") as Outcome.Success).value

        val row = checkNotNull(db.storyDetailDao().get("a")).json
        assertTrue(row.take(20), row.startsWith("v1:"))
        assertFalse("the title is on disk", opened.title in row)
        api.failure = IOException("down")
        assertEquals(Outcome.Success(opened), sealed.story("a"))
    }

    @Test
    fun `a sealed story moved under another key, or saved unsealed, is a miss`() = runTest {
        val sealed = sealing(aesBox())
        sealed.story("a")
        val row = checkNotNull(db.storyDetailDao().get("a"))
        db.storyDetailDao().upsert(row.copy(activityKey = "b"))
        repo.story("a")
        api.failure = IOException("down")

        assertEquals("another story's row", Outcome.Failure(DataError.Network.NoConnection), sealed.story("b"))
        assertEquals("a row from before sealing", Outcome.Failure(DataError.Network.NoConnection), sealed.story("a"))
    }

    @Test
    fun `a story that cannot be sealed is shown and not saved`() = runTest {
        val broken = AesGcmSecretBox { throw IllegalStateException("no key") }

        assertTrue(sealing(broken).story("a") is Outcome.Success)
        assertEquals(null, db.storyDetailDao().get("a"))
    }
}
