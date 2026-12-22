package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.github.darkpandawarrior.threatwatch.core.data.RecordingErrorReporter
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import java.time.Instant
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubscriptionRepositoryTest {
    private val http = ApiHarness()
    private val cache = SubscriptionCache()
    private val sink = RecordingSink()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repo = SubscriptionRepositoryImpl(http.api, cache, sink, appScope)

    @After fun tearDown() {
        appScope.cancel()
        http.close()
    }

    private fun refresh(
        limit: Int = 20,
        key: Int? = null,
    ) = LoadParams.Refresh<Int>(key, limit, false)

    private fun append(
        key: Int,
        limit: Int = 20,
    ) = LoadParams.Append(key, limit, false)

    private fun bodyOf(request: okhttp3.mockwebserver.RecordedRequest) = Json.parseToJsonElement(request.body.readUtf8()).jsonObject

    // ---- a write outlives the screen that asked for it ----

    private val daily =
        SubscriptionDraft(
            name = "Sub new",
            filters = SubscriptionFilters().with(FilterField.Categories, listOf("ransomware_activity")),
            cadenceKind = CadenceKind.Daily,
            time = LocalTime.of(9, 0),
        )

    private fun slow(body: String) =
        MockResponse().setHeader("Content-Type", "application/json").setBody(body).setHeadersDelay(300, TimeUnit.MILLISECONDS)

    private suspend fun awaitTrue(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(10) }

    @Test
    fun `a create finishes and reaches the cache and the list after its caller has left`() =
        runBlocking {
            val list = repo.newListSource()
            http.server.enqueue(slow(subJson("new")))
            val caller = launch(Dispatchers.Default) { repo.create(daily) }
            assertEquals("POST", http.server.takeRequest().method)
            caller.cancelAndJoin()

            awaitTrue { "new" in cache.state.value && list.invalid }
        }

    @Test
    fun `an edit finishes and reaches the cache and the list after its caller has left`() =
        runBlocking {
            cache.put(model("a"))
            val list = repo.newListSource()
            http.server.enqueue(slow(subJson("a", name = "Renamed", updatedAt = "2026-10-24T00:00:00Z")))
            val caller = launch(Dispatchers.Default) { repo.update("a", SubscriptionPatch(name = "Renamed")) }
            assertEquals("PATCH", http.server.takeRequest().method)
            caller.cancelAndJoin()

            awaitTrue { cache["a"]?.name == "Renamed" && list.invalid }
        }

    private fun requestMethods() = List(http.server.requestCount) { http.server.takeRequest().method }

    @Test
    fun `a create whose answer was lost is found again instead of being sent twice`() =
        runTest {
            http.enqueue("{}", code = 500)
            http.enqueue(pageJson(emptyList(), hasNext = false))
            assertIs<Outcome.Failure>(repo.create(daily))

            // The server was only slow: by the time the user tries again, the subscription is there.
            http.enqueue(pageJson(listOf(subJson("new")), hasNext = false))
            val again = repo.create(daily)

            assertEquals("new", assertIs<Outcome.Success<Subscription>>(again).value.id)
            assertEquals(listOf("POST", "GET", "GET"), requestMethods())
        }

    @Test
    fun `a create whose answer was lost succeeds at once when the server already has it`() =
        runTest {
            cache.put(model("old"))
            http.enqueue("{}", code = 500)
            http.enqueue(pageJson(listOf(subJson("old"), subJson("new")), hasNext = false))

            val result = repo.create(daily)

            assertEquals("new", assertIs<Outcome.Success<Subscription>>(result).value.id)
        }

    @Test
    fun `while the server cannot be asked, a lost create is not sent again`() =
        runTest {
            http.enqueue("{}", code = 500)
            http.enqueue("{}", code = 500)
            assertIs<Outcome.Failure>(repo.create(daily))

            http.enqueue("{}", code = 500)
            assertIs<Outcome.Failure>(repo.create(daily))

            assertEquals(listOf("POST", "GET", "GET"), requestMethods())
        }

    // ---- a next run that has passed ----

    private val fired = Instant.parse("2026-12-22T10:00:00Z")
    private val later = "2026-12-23T10:00:00Z"

    private fun held(
        id: String,
        paused: Boolean = false,
        nextFireAt: Instant? = fired,
    ) = cache.put(model(id, paused = paused).copy(nextFireAt = nextFireAt))

    private fun page(
        nextFireAt: String,
        vararg ids: String,
    ) = pageJson(ids.map { subJson(it, nextFireAt = nextFireAt) }, hasNext = false)

    @Test
    fun `one read answers for every subscription that is due, and the list follows`() =
        runTest {
            listOf("a", "b", "c").forEach { held(it) }
            val list = repo.newListSource()
            http.enqueue(page(later, "a", "b", "c"))

            repo.refreshDue(fired)

            assertEquals(1, http.server.requestCount)
            assertEquals(List(3) { Instant.parse(later) }, listOf("a", "b", "c").map { cache[it]?.nextFireAt })
            assertTrue(list.invalid)
        }

    @Test
    fun `nothing is read while nothing is due`() =
        runTest {
            held("ahead", nextFireAt = fired.plusSeconds(60))
            held("paused", paused = true)
            held("realtime", nextFireAt = null)

            repo.refreshDue(fired)

            assertEquals(0, http.server.requestCount)
        }

    @Test
    fun `screens asking at the same moment share one read`() =
        runBlocking {
            held("a")
            http.server.enqueue(slow(page(later, "a")))

            List(5) { launch(Dispatchers.Default) { repo.refreshDue(fired) } }.forEach { it.join() }

            assertEquals(1, http.server.requestCount)
        }

    @Test
    fun `a server that keeps sending the old time is asked less and less often`() =
        runTest {
            held("a")
            repeat(40) { http.enqueue(page(fired.toString(), "a")) }

            // The screens ask every half minute for a day.
            val asked =
                (0L..24 * 60 * 60 step 30).filter { second ->
                    val before = http.server.requestCount
                    repo.refreshDue(fired.plusSeconds(second))
                    http.server.requestCount > before
                }

            assertEquals(listOf(0L, 60L, 180L, 420L), asked.take(4), "the wait doubles")
            assertTrue(asked.size <= 30, "once an hour at most in the end, not ${asked.size} times")
        }

    @Test
    fun `a read that failed is tried again a minute later, and a new time starts over`() =
        runTest {
            held("a")
            http.enqueue("{}", code = 500)
            repo.refreshDue(fired)
            repo.refreshDue(fired.plusSeconds(30))
            assertEquals(1, http.server.requestCount)

            http.enqueue(page(later, "a"))
            repo.refreshDue(fired.plusSeconds(60))
            assertEquals(Instant.parse(later), cache["a"]?.nextFireAt)

            // The new time passes: asked at once.
            http.enqueue(page("2026-12-24T10:00:00Z", "a"))
            repo.refreshDue(Instant.parse(later))
            assertEquals(3, http.server.requestCount)
        }

    // ---- list ----

    @Test
    fun `list pages by offset, fills the cache and stops when there is no next page`() =
        runTest {
            val source = repo.newListSource()
            http.enqueue(pageJson(listOf(subJson("a"), subJson("b")), hasNext = true))
            val first = source.load(refresh()) as LoadResult.Page
            assertEquals(listOf("a", "b"), first.data.map { it.id })
            assertEquals(2, first.nextKey)
            assertEquals(setOf("a", "b"), cache.state.value.keys)
            val r1 = http.server.takeRequest()
            assertEquals("/news-subscriptions?limit=20&offset=0", r1.path)

            http.enqueue(pageJson(listOf(subJson("c")), hasNext = false, offset = 2))
            val second = source.load(append(2)) as LoadResult.Page
            assertNull(second.nextKey)
            assertEquals("/news-subscriptions?limit=20&offset=2", http.server.takeRequest().path)
        }

    @Test
    fun `cache writes do not re-emit the list PagingData`() =
        runTest(UnconfinedTestDispatcher()) {
            // A PagingData can be collected once; re-emitting it on every page load crashed the screen on device.
            val emitted = mutableListOf<Any>()
            val job = launch { repo.subscriptions().collect { emitted += it } }
            cache.put(model("a"))
            cache.put(model("b"))
            job.cancel()
            assertEquals(1, emitted.size)
        }

    @Test
    fun `list clamps the load size to the API cap of 50`() =
        runTest {
            http.enqueue(pageJson(emptyList(), hasNext = false))
            repo.newListSource().load(refresh(limit = 60))
            assertEquals("/news-subscriptions?limit=50&offset=0", http.server.takeRequest().path)
        }

    @Test
    fun `a server error is a typed load error and a non-fatal report`() =
        runTest {
            http.enqueue("{}", code = 503)
            val result = repo.newListSource().load(refresh())
            val error = (result as LoadResult.Error).throwable.toDataError()
            assertEquals(DataError.Network.Server(503), error)
            assertEquals(listOf(NetworkError.Server(503) to "subscriptions.list"), sink.reports.toList())
        }

    @Test
    fun `a paging error keeps its kind for the screen, so offline is told from a fault`() =
        runTest {
            http.server.shutdown()
            val list = repo.newListSource().load(refresh()) as LoadResult.Error
            assertEquals(DataError.Network.NoConnection, list.throwable.toDataError())
            val matches = repo.newMatchesSource("a").load(refresh()) as LoadResult.Error
            assertEquals(DataError.Network.NoConnection, matches.throwable.toDataError())
        }

    @Test
    fun `a malformed subscription is a serialization failure, reported`() =
        runTest {
            http.enqueue(pageJson(listOf(subJson("a", cadence = """"cadence":"fortnightly"""")), hasNext = false))
            val result = repo.newListSource().load(refresh()) as LoadResult.Error
            assertEquals(DataError.Network.Unknown, result.throwable.toDataError())
            assertIs<NetworkError.Serialization>(sink.reports.single().first)
        }

    // ---- get ----

    @Test
    fun `get serves the cache without a request`() =
        runTest {
            cache.put(model("a"))
            assertEquals("a", (repo.get("a") as Outcome.Success).value.id)
            assertEquals(0, http.server.requestCount)
        }

    @Test
    fun `get on a cache miss walks the list and caches what it saw`() =
        runTest {
            http.enqueue(pageJson((1..2).map { subJson("p$it") }, hasNext = true))
            http.enqueue(pageJson(listOf(subJson("target")), hasNext = false))
            assertEquals("target", (repo.get("target") as Outcome.Success).value.id)
            assertEquals(setOf("p1", "p2", "target"), cache.state.value.keys)
        }

    @Test
    fun `get of an unknown id is NotFound`() =
        runTest {
            http.enqueue(pageJson(listOf(subJson("x")), hasNext = false))
            assertEquals(Outcome.Failure(DataError.NotFound), repo.get("nope"))
        }

    // ---- writes reach the screens ----

    private suspend fun loadedListSource(vararg items: String): OffsetPagingSource<io.github.darkpandawarrior.threatwatch.core.model.Subscription> {
        val source = repo.newListSource()
        http.enqueue(pageJson(items.toList(), hasNext = false))
        source.load(refresh())
        return source
    }

    @Test
    fun `an edit reloads the list and reaches anyone observing the subscription`() =
        runTest {
            val source = loadedListSource(subJson("a", name = "Before"))
            http.enqueue(subJson("a", name = "After", updatedAt = "2026-10-24T00:00:00Z"))

            repo.update("a", SubscriptionPatch(name = "After"))

            assertTrue(source.invalid, "the list refetches without a pull to refresh")
            assertEquals("After", repo.observe("a").first()?.name)
        }

    @Test
    fun `a pause that changes nothing else leaves the list where it is`() =
        runTest {
            val source = loadedListSource(subJson("a"))
            http.enqueue(subJson("a", paused = true, updatedAt = "2026-10-24T00:00:00Z"))

            repo.send("a", true)

            assertFalse(source.invalid)
        }

    @Test
    fun `a resume that moves the next fire time reloads the list`() =
        runTest {
            val source = loadedListSource(subJson("a", paused = true, nextFireAt = "2026-10-24T09:00:00Z"))
            http.enqueue(subJson("a", updatedAt = "2026-10-24T10:00:00Z", nextFireAt = "2026-10-25T09:00:00Z"))

            repo.send("a", false)

            assertTrue(source.invalid)
        }

    @Test
    fun `reading a subscription back asks the server even when a copy is cached`() =
        runTest {
            cache.put(model("a"))
            http.enqueue(pageJson(listOf(subJson("a", paused = true, updatedAt = "2026-10-24T00:00:00Z")), hasNext = false))

            assertEquals(true, (repo.read("a") as Outcome.Success).value.isPaused)
            assertEquals(1, http.server.requestCount)
            assertEquals(true, cache["a"]?.isPaused)
        }

    // ---- create ----

    private fun draft() =
        SubscriptionDraft(
            name = "Healthcare",
            filters = SubscriptionFilters(mapOf(FilterField.TargetSectors to listOf("Healthcare"))),
            cadenceKind = CadenceKind.Daily,
            time = LocalTime.of(9, 0),
        )

    @Test
    fun `create posts the body, caches the result and refreshes the list`() =
        runTest {
            val source = repo.newListSource()
            http.enqueue(subJson("new", name = "Healthcare"), code = 201)
            val created = (repo.create(draft()) as Outcome.Success).value
            assertEquals("new", created.id)
            assertEquals(created, cache["new"])
            val body = bodyOf(http.server.takeRequest())
            assertEquals("daily", body.getValue("cadence").jsonPrimitive.content)
            assertEquals("09:00:00", body.getValue("cadence_time").jsonPrimitive.content)
            assertTrue("cadence_minute" !in body && "categories" !in body, "unset keys are omitted on create")
            assertTrue(source.invalid, "the list source is invalidated so the pager refetches")
        }

    @Test
    fun `an invalid draft never reaches the network`() =
        runTest {
            val outcome = repo.create(draft().copy(name = " "))
            assertEquals(Outcome.Failure(DataError.Validation("name", "Name must not be blank")), outcome)
            assertEquals(0, http.server.requestCount)
        }

    @Test
    fun `a 422 names the field`() =
        runTest {
            http.enqueue("""{"detail":"cadence_minute must be unset","field":"cadence_minute"}""", code = 422)
            val outcome = repo.create(draft())
            assertEquals(Outcome.Failure(DataError.Validation("cadence_minute", "cadence_minute must be unset")), outcome)
            assertTrue(sink.reports.isEmpty(), "the user's 4xx is not a non-fatal")
        }

    // ---- update ----

    @Test
    fun `update sends changed keys only, explicit cadence nulls, and caches the response`() =
        runTest {
            http.enqueue(subJson("a", name = "Renamed", updatedAt = "2026-10-24T00:00:00Z"))
            val patch = SubscriptionPatch(name = "Renamed", cadence = Cadence.Hourly(15), isPaused = true)
            val updated = (repo.update("a", patch) as Outcome.Success).value
            assertEquals("Renamed", cache["a"]?.name)
            assertEquals(updated, cache["a"])
            val request = http.server.takeRequest()
            assertEquals("PATCH", request.method)
            assertEquals("/news-subscriptions/a", request.path)
            val body = bodyOf(request)
            assertEquals(setOf("name", "cadence", "cadence_minute", "cadence_time", "cadence_day_of_week", "cadence_day_of_month", "cadence_month"), body.keys)
            assertEquals(JsonNull, body["cadence_time"], "an unset cadence field is an explicit null on the wire")
            assertEquals("15", body.getValue("cadence_minute").jsonPrimitive.content)
        }

    @Test
    fun `an empty patch sends nothing`() =
        runTest {
            cache.put(model("a"))
            assertEquals("a", (repo.update("a", SubscriptionPatch(isPaused = true)) as Outcome.Success).value.id)
            assertEquals(0, http.server.requestCount)
        }

    @Test
    fun `the pause sender patches only is_paused`() =
        runTest {
            http.enqueue(subJson("a", paused = true, updatedAt = "2026-10-24T00:00:00Z"))
            assertTrue((repo.send("a", true) as Outcome.Success).value.isPaused)
            assertEquals("""{"is_paused":true}""", http.server.takeRequest().body.readUtf8())
            assertTrue(cache["a"]!!.isPaused)
        }

    // ---- delete ----

    @Test
    fun `delete removes from the cache and refreshes the list`() =
        runTest {
            cache.put(model("a"))
            val source = repo.newListSource()
            http.enqueue("", code = 204)
            assertEquals(Outcome.Success(Unit), repo.delete("a"))
            assertNull(cache["a"])
            assertTrue(source.invalid)
        }

    @Test
    fun `deleting something already gone succeeds`() =
        runTest {
            cache.put(model("a"))
            http.enqueue("""{"detail":"not found"}""", code = 404)
            assertEquals(Outcome.Success(Unit), repo.delete("a"))
            assertNull(cache["a"])
        }

    @Test
    fun `a failed delete keeps the cache`() =
        runTest {
            cache.put(model("a"))
            http.enqueue("{}", code = 500)
            assertEquals(Outcome.Failure(DataError.Network.Server(500)), repo.delete("a"))
            assertEquals("a", cache["a"]?.id)
        }

    // ---- matches ----

    @Test
    fun `matches page by offset and map to cards`() =
        runTest {
            http.enqueue(pageJson(listOf(cardJson("k1"), cardJson("k2")), hasNext = true))
            val page = repo.newMatchesSource("a").load(refresh()) as LoadResult.Page
            assertEquals(listOf("k1", "k2"), page.data.map { it.activityKey })
            assertEquals(2, page.nextKey)
            assertEquals("/news-subscriptions/a/matches?limit=20&offset=0", http.server.takeRequest().path)
        }

    @Test
    fun `matches report the server's total, not the size of the page`() =
        runTest {
            val page = pageJson(listOf(cardJson("k1")), hasNext = true).replace("\"count\":1", "\"count\":42")
            http.enqueue(page)
            val totals = mutableListOf<Int>()
            repo.newMatchesSource("a", totals::add).load(refresh())
            assertEquals(listOf(42), totals)
        }

    @Test
    fun `window matches load every page up to the 200 cap, with the window block`() =
        runTest {
            val window = """"window":{"id":"w1","window_start_at":"2026-10-23T00:00:00Z","window_end_at":"2026-10-23T01:00:00Z","matched_count":230,"sent_at":"2026-10-23T01:00:05Z"},"""
            fun page(from: Int) = pageJson((from until from + 50).map { cardJson("k$it") }, hasNext = true, offset = from, extra = window)
            listOf(0, 50, 100, 150, 200).forEach { http.enqueue(page(it)) }
            val result = (repo.windowMatches("a", "w1") as Outcome.Success).value
            assertEquals(200, result.stories.size)
            assertEquals("w1", result.window.id)
            assertEquals(230, result.window.matchedCount)
            assertEquals(4, http.server.requestCount, "at most four calls at limit 50")
            assertEquals("/news-subscriptions/a/windows/w1/matches?limit=50&offset=150", (1..4).map { http.server.takeRequest().path }.last())
        }

    @Test
    fun `window matches stop at the last page`() =
        runTest {
            val window = """"window":{"id":"w1","window_start_at":"2026-10-23T00:00:00Z","window_end_at":"2026-10-23T01:00:00Z","matched_count":3,"sent_at":"2026-10-23T01:00:05Z"},"""
            http.enqueue(pageJson(listOf(cardJson("k1"), cardJson("k2"), cardJson("k3")), hasNext = false, extra = window))
            assertEquals(3, (repo.windowMatches("a", "w1") as Outcome.Success).value.stories.size)
            assertEquals(1, http.server.requestCount)
        }

    @Test
    fun `a window whose page count disagrees with matched_count is recorded once`() =
        runTest {
            val reporter = RecordingErrorReporter()
            val repo = SubscriptionRepositoryImpl(http.api, cache, sink, appScope, reporter)

            suspend fun load(
                matched: Int,
                count: Int,
            ): Int {
                val window = """"window":{"id":"w1","window_start_at":"2026-10-23T00:00:00Z","window_end_at":"2026-10-23T01:00:00Z","matched_count":$matched,"sent_at":"2026-10-23T01:00:05Z"},"""
                val page = pageJson(listOf(cardJson("k1"), cardJson("k2")), hasNext = false, extra = window).replace("\"count\":2", "\"count\":$count")
                http.enqueue(page)
                reporter.recorded.clear()
                repo.windowMatches("a", "w1")
                return reporter.recorded.size
            }

            assertEquals(0, load(matched = 2, count = 2))
            assertEquals(1, load(matched = 3, count = 2))
            assertEquals(0, load(matched = 250, count = 2), "over the server's cap the two always differ")
        }

    @Test
    fun `a failing later window page fails the whole load`() =
        runTest {
            val window = """"window":{"id":"w1","window_start_at":"2026-10-23T00:00:00Z","window_end_at":"2026-10-23T01:00:00Z","matched_count":90,"sent_at":"2026-10-23T01:00:05Z"},"""
            http.enqueue(pageJson((1..50).map { cardJson("k$it") }, hasNext = true, extra = window))
            http.enqueue("{}", code = 502)
            assertEquals(Outcome.Failure(DataError.Network.Server(502)), repo.windowMatches("a", "w1"))
        }

    @Test
    fun `match story maps the full story`() =
        runTest {
            http.enqueue(
                """{"activity_key":"k1","title":"T","section_label":"Ransomware","published_ts":"2026-10-23T12:25:58Z","tlp":"AMBER+STRICT","actor_names":["LockBit"]}""",
            )
            val story = (repo.match("a", "k1") as Outcome.Success).value
            assertEquals(io.github.darkpandawarrior.threatwatch.core.model.Tlp.AmberStrict, story.tlp)
            assertEquals(listOf("LockBit"), story.actorNames)
            assertEquals("/news-subscriptions/a/matches/k1?is_expand=true", http.server.takeRequest().path)
        }

    // ---- a save that the server does not answer ----

    /** A server that takes a write and never answers it. Reads go to the local server as usual. */
    private val silent =
        object : ThreatWatchApi by http.api {
            override suspend fun createSubscription(body: CreateSubscriptionRequest): SubscriptionDto = awaitCancellation()

            override suspend fun patchSubscription(
                id: String,
                body: JsonObject,
            ): SubscriptionDto = awaitCancellation()
        }

    @Test
    fun `a save is given up after twenty seconds`() =
        runTest {
            val repo = SubscriptionRepositoryImpl(silent, cache, sink, appScope())

            assertEquals(Outcome.Failure(DataError.Network.Timeout), repo.create(daily))
            assertEquals(20_000, testScheduler.currentTime)
            assertEquals(Outcome.Failure(DataError.Network.Timeout), repo.update("a", SubscriptionPatch(name = "Renamed")))
            assertEquals(40_000, testScheduler.currentTime)
        }

    @Test
    fun `saving again after a create was given up looks before it sends`() =
        runBlocking {
            val repo = SubscriptionRepositoryImpl(silent, cache, sink, appScope)
            repo.writeLimit = 300.milliseconds
            assertEquals(Outcome.Failure(DataError.Network.Timeout), repo.create(daily))

            // It had reached the server after all: the next save finds it and sends nothing.
            http.enqueue(pageJson(listOf(subJson("new")), hasNext = false))
            repo.writeLimit = 10.seconds
            assertEquals("new", assertIs<Outcome.Success<Subscription>>(repo.create(daily)).value.id)
            assertEquals(listOf("GET"), requestMethods())
        }

    @Test
    fun `a reply that arrives a few bytes at a time is given up on too`() =
        runBlocking {
            repo.writeLimit = 500.milliseconds
            cache.put(model("a"))
            http.server.enqueue(
                MockResponse().setHeader("Content-Type", "application/json").setBody(subJson("a")).throttleBody(8, 200, TimeUnit.MILLISECONDS),
            )

            val result = withTimeout(5_000) { repo.update("a", SubscriptionPatch(name = "Renamed")) }

            assertEquals(Outcome.Failure(DataError.Network.Timeout), result)
        }
}
