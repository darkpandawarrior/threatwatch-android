package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.ApiHarness
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.cardJson
import io.github.darkpandawarrior.threatwatch.core.data.subscription.pageJson
import io.github.darkpandawarrior.threatwatch.core.data.subscription.subJson
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

class InsightRepositoryTest {
    private val harness = ApiHarness()
    private val cache = SubscriptionCache()
    private val repository = InsightRepositoryImpl(harness.api, NoOpErrorReporter, cache)
    private val from = Instant.parse("2026-12-15T03:30:00Z")
    private val to = Instant.parse("2026-12-22T03:30:00Z")

    @After
    fun close() = harness.close()

    private val filters =
        SubscriptionFilters()
            .with(FilterField.Actors, listOf("Akira"))
            .with(FilterField.RansomwareFamilies, listOf("LockBit 3.0"))
            .with(FilterField.Categories, listOf("ransomware_activity"))

    @Test
    fun `one request for up to fifty cards under the feed's parameter names, with the server's total`() =
        runTest {
            harness.enqueue(pageJson(listOf(cardJson("a")), hasNext = true).replace("\"count\":1", "\"count\":51"))

            val sample = (repository.cardsIn(filters, from, to) as Outcome.Success).value

            assertEquals(listOf("a"), sample.cards.map { it.activityKey })
            assertEquals(51, sample.serverCount)
            val url = checkNotNull(harness.server.takeRequest(5, TimeUnit.SECONDS)).requestUrl!!
            assertEquals("50", url.queryParameter("limit"))
            assertEquals("0", url.queryParameter("offset"))
            assertEquals("false", url.queryParameter("is_expand"))
            assertEquals(listOf("Akira"), url.queryParameterValues("actor_names"))
            assertEquals(listOf("LockBit 3.0"), url.queryParameterValues("malware"))
            assertEquals(listOf("ransomware_activity"), url.queryParameterValues("section_key"))
            assertEquals("2026-12-15T03:30:00Z", url.queryParameter("published_from"))
            assertEquals("2026-12-22T03:30:00Z", url.queryParameter("published_to"))
            assertEquals(1, harness.server.requestCount)
        }

    @Test
    fun `more pages are read when asked, and never more than that`() =
        runTest {
            fun page(keys: IntRange) = pageJson(keys.map { cardJson("s$it") }, hasNext = true).replace(Regex("\"count\":\\d+"), "\"count\":640")
            repeat(5) { harness.enqueue(page(it * 50 until (it + 1) * 50)) }

            val sample = (repository.cardsIn(filters, from, to, pages = 4) as Outcome.Success).value

            assertEquals(200 to 640, sample.cards.distinctBy { it.activityKey }.size to sample.serverCount)
            assertEquals(4, harness.server.requestCount)
            assertEquals(listOf("0", "50", "100", "150"), List(4) { requestedUrl().queryParameter("offset") })
        }

    @Test
    fun `a server error is a typed failure`() =
        runTest {
            harness.enqueue("{}", code = 500)
            assertEquals(Outcome.Failure(DataError.Network.Server(500)), repository.cardsIn(filters, from, to))
        }

    private fun storyJson(key: String) =
        """{"activity_key":"$key","title":"T $key","section_label":"Ransomware","published_ts":"2026-12-20T10:00:00Z",""" +
            """"actor_names":["Akira"]}"""

    private fun storyPage(
        keys: IntRange,
        count: Int,
        hasNext: Boolean,
    ) = pageJson(keys.map { storyJson("s$it") }, hasNext).replace(Regex("\"count\":\\d+"), "\"count\":$count")

    private fun requestedUrl() = checkNotNull(harness.server.takeRequest(5, TimeUnit.SECONDS)).requestUrl!!

    @Test
    fun `a window is read in pages of expanded stories between the two times`() =
        runTest {
            harness.enqueue(storyPage(0..49, count = 60, hasNext = true))
            harness.enqueue(storyPage(50..59, count = 60, hasNext = false))

            val sample = (repository.storiesIn(from, to) as Outcome.Success).value

            assertEquals(60, sample.stories.size)
            assertEquals(60, sample.serverCount)
            assertEquals(listOf("Akira"), sample.stories.first().actorNames)
            val first = requestedUrl()
            assertEquals("true", first.queryParameter("is_expand"))
            assertEquals("50", first.queryParameter("limit"))
            assertEquals("0", first.queryParameter("offset"))
            assertEquals("2026-12-15T03:30:00Z", first.queryParameter("published_from"))
            assertEquals("2026-12-22T03:30:00Z", first.queryParameter("published_to"))
            assertEquals("50", requestedUrl().queryParameter("offset"))
        }

    @Test
    fun `no more than four pages are read, and the server's count says what was left`() =
        runTest {
            repeat(5) { harness.enqueue(storyPage(it * 50 until (it + 1) * 50, count = 640, hasNext = true)) }

            val sample = (repository.storiesIn(from, to) as Outcome.Success).value

            assertEquals(200 to 640, sample.stories.size to sample.serverCount)
            assertEquals(4, harness.server.requestCount)
        }

    @Test
    fun `a window that fails part way is a failure`() =
        runTest {
            harness.enqueue(storyPage(0..49, count = 60, hasNext = true))
            harness.enqueue("{}", code = 500)
            assertEquals(Outcome.Failure(DataError.Network.Server(500)), repository.storiesIn(from, to))
        }

    @Test
    fun `every page of subscriptions is read and remembered`() =
        runTest {
            harness.enqueue(pageJson(listOf(subJson("a")), hasNext = true))
            harness.enqueue(pageJson(listOf(subJson("b", paused = true)), hasNext = false))

            val all = (repository.allSubscriptions() as Outcome.Success).value

            assertEquals(listOf("a", "b"), all.map { it.id })
            assertEquals(true, cache["b"]?.isPaused)
            assertEquals("0", requestedUrl().queryParameter("offset"))
            assertEquals("1", requestedUrl().queryParameter("offset"))
        }

    @Test
    fun `a failed second page of subscriptions fails the whole list`() =
        runTest {
            harness.enqueue(pageJson(listOf(subJson("a")), hasNext = true))
            harness.enqueue("{}", code = 500)
            assertEquals(Outcome.Failure(DataError.Network.Server(500)), repository.allSubscriptions())
        }

    @Test
    fun `a page that promises more and brings nothing fails the list`() =
        runTest {
            harness.enqueue(pageJson(emptyList(), hasNext = true))
            assertEquals(Outcome.Failure(DataError.Network.Unknown), repository.allSubscriptions())
        }

    @Test
    fun `a list longer than a thousand rows is read to its end`() =
        runTest {
            repeat(21) { page ->
                harness.enqueue(pageJson((0 until 50).map { subJson("s${page * 50 + it}") }, hasNext = page < 20))
            }

            val all = repository.allSubscriptions()

            assertEquals(1050, (all as Outcome.Success).value.size)
        }
}
