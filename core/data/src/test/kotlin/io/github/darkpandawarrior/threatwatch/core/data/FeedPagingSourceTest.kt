package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Clock

private class RecordingReporter : ErrorReporter {
    val recorded = mutableListOf<Pair<Throwable, Map<String, String>>>()

    override fun recordNonFatal(throwable: Throwable, keys: Map<String, String>) {
        recorded += throwable to keys
    }
}

class FeedPagingSourceTest {
    private val api = FakeThreatWatchApi((1..45).map { cardDto(it) })
    private val reporter = RecordingReporter()
    private var total: Int? = null

    private fun source(query: FeedQuery = FeedQuery()) = FeedPagingSource(api, query, reporter, Clock.systemUTC()) { total = it }

    private fun refresh(key: Int? = null, size: Int = 20) = LoadParams.Refresh(key, size, false)

    private fun append(key: Int, size: Int = 20) = LoadParams.Append(key, size, false)

    @Test
    fun `refresh loads the first page and points at the next offset`() = runTest {
        val page = source().load(refresh()) as LoadResult.Page
        assertEquals(20, page.data.size)
        assertEquals("story-1", page.data.first().activityKey)
        assertEquals(20, page.nextKey)
        assertNull(page.prevKey)
        assertEquals(FeedCall(limit = 20, offset = 0, sectionKeys = null, q = null), api.feedCalls.single())
    }

    @Test
    fun `append asks for the key as offset and walks to the end`() = runTest {
        val src = source()
        val second = src.load(append(20)) as LoadResult.Page
        assertEquals(20, api.feedCalls.last().offset)
        assertEquals("story-21", second.data.first().activityKey)
        assertEquals(40, second.nextKey)

        val last = src.load(append(40)) as LoadResult.Page
        assertEquals(5, last.data.size)
        assertNull("has_next=false ends paging", last.nextKey)
    }

    @Test
    fun `a story published between two pages does not repeat one already loaded`() = runTest {
        val src = source()
        val first = src.load(refresh()) as LoadResult.Page
        api.stories = listOf(cardDto(100)) + api.stories
        val second = src.load(append(20)) as LoadResult.Page

        val keys = (first.data + second.data).map { it.activityKey }
        assertEquals("a repeated key crashes the list", keys.distinct(), keys)
        assertEquals("the next offset counts what the server sent, not what was kept", 40, second.nextKey)
    }

    @Test
    fun `paging ends before an offset the server refuses`() = runTest {
        api.stories = (1..10_100).map { cardDto(it) }
        assertEquals("10000 itself may be asked", 10_000, (source().load(append(9_980)) as LoadResult.Page).nextKey)
        assertNull((source().load(append(9_990)) as LoadResult.Page).nextKey)
    }

    @Test
    fun `the server's total count is reported with each page`() = runTest {
        source().load(refresh())
        assertEquals(45, total)
    }

    @Test
    fun `section and trimmed search text reach the api, blank text does not`() = runTest {
        source(FeedQuery(sectionKey = "ransomware", text = "  qilin ")).load(refresh())
        assertEquals(listOf("ransomware"), api.feedCalls.last().sectionKeys)
        assertEquals("qilin", api.feedCalls.last().q)

        source(FeedQuery(text = "   ")).load(refresh())
        assertNull(api.feedCalls.last().q)
    }

    @Test
    fun `an empty page that claims has_next does not loop`() = runTest {
        api.stories = emptyList()
        val page = source().load(refresh()) as LoadResult.Page
        assertTrue(page.data.isEmpty())
        assertNull(page.nextKey)
    }

    @Test
    fun `offline and timeout become typed errors, not raw exceptions`() = runTest {
        api.failure = IOException("down")
        assertEquals(DataError.Network.NoConnection, (source().load(refresh()) as LoadResult.Error).throwable.toDataError())

        api.failure = SocketTimeoutException()
        assertEquals(DataError.Network.Timeout, (source().load(refresh()) as LoadResult.Error).throwable.toDataError())
        assertTrue("offline and timeout are not worth a non-fatal", reporter.recorded.isEmpty())
    }

    @Test
    fun `a 5xx is a typed server error and is reported once`() = runTest {
        api.failure = HttpException(Response.error<Any>(503, "".toResponseBody()))
        val error = source().load(refresh()) as LoadResult.Error
        assertTrue(error.throwable is DataException)
        assertEquals(DataError.Network.Server(503), error.throwable.toDataError())
        assertEquals("feed", reporter.recorded.single().second["endpoint"])
    }

    @Test
    fun `a refresh while scrolled down starts from the top, because nothing loads above a later offset`() = runTest {
        val src = source()
        val pages = listOf(src.load(refresh()) as LoadResult.Page)
        val state = androidx.paging.PagingState(pages, anchorPosition = 40, config = androidx.paging.PagingConfig(20, initialLoadSize = 20), leadingPlaceholderCount = 0)
        assertNull(src.getRefreshKey(state))
    }
}
