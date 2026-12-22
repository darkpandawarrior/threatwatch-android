package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchTest {
    private fun query(
        entities: SubscriptionFilters = SubscriptionFilters(),
        section: String? = null,
    ) = FeedQuery(sectionKey = section, filters = FeedFilters(entities = entities))

    @Test
    fun `one value is the name`() {
        val watch = query(SubscriptionFilters().with(FilterField.Actors, listOf("Akira"))).toWatch(emptyMap())
        assertEquals(Watch(WatchSeed("Akira", mapOf("actors" to listOf("Akira"))), emptyList()), watch)
    }

    @Test
    fun `the name takes two values in field order and counts the rest`() {
        val entities =
            SubscriptionFilters()
                .with(FilterField.TargetCountries, listOf("India"))
                .with(FilterField.Actors, listOf("Akira", "Qilin"))
                .with(FilterField.RansomwareFamilies, listOf("LockBit 3.0"))
        val seed = query(entities).toWatch(emptyMap()).seed!!
        assertEquals("Akira, Qilin +2", seed.name)
        assertEquals(listOf("actors", "ransomware_families", "target_countries"), seed.filters.keys.toList())
    }

    @Test
    fun `a selected section becomes the category and is named by its label`() {
        val watch =
            query(SubscriptionFilters().with(FilterField.Categories, listOf("ignored")), section = "incidents_and_breaches")
                .toWatch(mapOf("incidents_and_breaches" to "Incidents and Breaches", "unused" to "Unused"))
        assertEquals(
            WatchSeed(
                "Incidents and Breaches",
                mapOf("categories" to listOf("incidents_and_breaches")),
                mapOf("incidents_and_breaches" to "Incidents and Breaches"),
            ),
            watch.seed,
        )
    }

    @Test
    fun `everything a subscription cannot express is listed`() {
        val filters =
            FeedFilters(
                ransomware = true,
                tlp = setOf(Tlp.Red),
                confidence = setOf(Confidence.High),
                published = PublishedRange.Within(Duration.ofDays(7)),
                entities = SubscriptionFilters().with(FilterField.Vendors, listOf("Fortinet")),
                cves = listOf("CVE-2026-0001"),
            )
        val watch = FeedQuery(text = "vpn", filters = filters).toWatch(emptyMap())
        assertEquals(LeftOut.entries.toList(), watch.leftOut)
        assertEquals(mapOf("vendors" to listOf("Fortinet")), watch.seed!!.filters)
    }

    @Test
    fun `a vulnerability on its own cannot be watched`() {
        val watch = FeedQuery(filters = FeedFilters(cves = listOf("CVE-2026-0001"))).toWatch(emptyMap())
        assertNull(watch.seed)
        assertEquals(listOf(LeftOut.Cve), watch.leftOut)
    }

    @Test
    fun `a seed survives the trip through a route`() {
        val seed = WatchSeed("Akira", mapOf("actors" to listOf("Akira"), "newer_field" to listOf("x")), mapOf("a" to "A"))
        assertEquals(seed, decodeWatchSeed(seed.encode()))
        assertEquals(SubscriptionFilters().with(FilterField.Actors, listOf("Akira")), seed.toFilters())
        assertNull(decodeWatchSeed("Akira"))
    }
}
