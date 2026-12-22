package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingSource.LoadParams
import io.github.darkpandawarrior.threatwatch.core.data.subscription.ApiHarness
import io.github.darkpandawarrior.threatwatch.core.data.subscription.cardJson
import io.github.darkpandawarrior.threatwatch.core.data.subscription.pageJson
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

private class TickingClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now
}

/** The feed filters as the server receives them, through the real Retrofit stack. */
class FeedFilterWireTest {
    private val harness = ApiHarness()
    private val clock = TickingClock(Instant.parse("2026-12-22T10:15:30.987Z"))

    @After
    fun close() = harness.close()

    private fun source(query: FeedQuery) = FeedPagingSource(harness.api, query, NoOpErrorReporter, clock) {}

    private fun FeedPagingSource.requestUrl(key: Int? = null): HttpUrl =
        runBlocking {
            harness.enqueue(pageJson(listOf(cardJson("a")), hasNext = true))
            load(LoadParams.Refresh(key, 20, false))
            checkNotNull(harness.server.takeRequest(5, TimeUnit.SECONDS)).requestUrl!!
        }

    private fun entities(vararg picks: Pair<FilterField, List<String>>) = SubscriptionFilters(mapOf(*picks))

    @Test
    fun `no filters send no filter parameters`() {
        assertEquals(setOf("is_expand", "limit", "offset"), source(FeedQuery()).requestUrl().queryParameterNames)
    }

    @Test
    fun `every filter reaches the server under its documented name, repeated per value`() {
        val filters =
            FeedFilters(
                ransomware = true,
                tlp = setOf(Tlp.Clear, Tlp.AmberStrict, Tlp.Unknown),
                confidence = setOf(Confidence.High, Confidence.Low),
                published = PublishedRange.Between(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-10T23:59:59Z")),
                entities =
                    entities(
                        FilterField.Categories to listOf("ransomware_activity"),
                        FilterField.Actors to listOf("LockBit", "Akira"),
                        FilterField.RansomwareFamilies to listOf("LockBit 3.0"),
                        FilterField.Products to listOf("FortiOS"),
                        FilterField.Vendors to listOf("Fortinet"),
                        FilterField.Tools to listOf("Cobalt Strike"),
                        FilterField.Techniques to listOf("T1486"),
                        FilterField.TargetSectors to listOf("Healthcare"),
                        FilterField.TargetCountries to listOf("India"),
                    ),
                cves = listOf("CVE-2026-0001", "CVE-2026-0002"),
            )
        val url = source(FeedQuery(filters = filters)).requestUrl()

        fun sent(name: String) = url.queryParameterValues(name).filterNotNull().toSet()
        assertEquals(setOf("true"), sent("is_ransomware"))
        assertEquals(setOf("Clear", "Amber+Strict"), sent("tlp"))
        assertEquals(setOf("High", "Low"), sent("confidence"))
        assertEquals(setOf("2026-12-01T00:00:00Z"), sent("published_from"))
        assertEquals(setOf("2026-12-10T23:59:59Z"), sent("published_to"))
        assertEquals(setOf("ransomware_activity"), sent("section_key"))
        assertEquals(setOf("LockBit", "Akira"), sent("actor_names"))
        assertEquals(setOf("LockBit 3.0"), sent("malware"))
        assertEquals(setOf("FortiOS"), sent("products"))
        assertEquals(setOf("Fortinet"), sent("vendors"))
        assertEquals(setOf("Cobalt Strike"), sent("tools"))
        assertEquals(setOf("T1486"), sent("techniques"))
        assertEquals(setOf("Healthcare"), sent("target_sectors"))
        assertEquals(setOf("India"), sent("target_countries"))
        assertEquals(setOf("CVE-2026-0001", "CVE-2026-0002"), sent("cves"))
        assertNull("the API has no sort parameter", url.queryParameter("sort"))
    }

    @Test
    fun `the selected section wins over picked categories`() {
        val filters = FeedFilters(entities = entities(FilterField.Categories to listOf("incidents_and_breaches")))
        val url = source(FeedQuery(sectionKey = "ransomware_activity", filters = filters)).requestUrl()
        assertEquals(listOf("ransomware_activity"), url.queryParameterValues("section_key"))
    }

    @Test
    fun `a relative range is counted from the clock once per list, so pages do not drift`() {
        val query = FeedQuery(filters = FeedFilters(published = PublishedRange.Within(Duration.ofHours(24))))
        val first = source(query)
        assertEquals("2026-12-21T10:15:30Z", first.requestUrl().queryParameter("published_from"))
        clock.now = clock.now.plus(Duration.ofHours(1))
        assertEquals("the next page keeps the window", "2026-12-21T10:15:30Z", first.requestUrl(key = 20).queryParameter("published_from"))
        val refreshed = source(query).requestUrl()
        assertEquals("a refresh moves it", "2026-12-21T11:15:30Z", refreshed.queryParameter("published_from"))
        assertNull(refreshed.queryParameter("published_to"))
    }
}
