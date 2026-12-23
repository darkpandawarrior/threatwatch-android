package io.github.darkpandawarrior.threatwatch.feature.insights

import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WatchSeed
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration

class RadarLinksTest {
    private val from = NOW - Duration.ofDays(7)

    @Test
    fun `a row opens its name within the window it was counted in`() {
        assertEquals(
            FeedFilters(
                entities = SubscriptionFilters().with(FilterField.TargetCountries, listOf("India")),
                published = PublishedRange.Between(from, NOW),
            ),
            storiesAbout(EntityField.Country, "India", from, NOW),
        )
        assertEquals(
            FeedFilters(cves = listOf("CVE-2026-0001"), published = PublishedRange.Between(from, NOW)),
            storiesAbout(EntityField.Cve, "CVE-2026-0001", from, NOW),
        )
    }

    @Test
    fun `watching a name keeps only the name, so nothing is left out`() {
        val watch = watchFor(EntityField.Malware, "LockBit 3.0")
        assertEquals(WatchSeed("LockBit 3.0", mapOf("ransomware_families" to listOf("LockBit 3.0"))), watch.seed)
        assertEquals(emptyList<Any>(), watch.leftOut)
        assertNull(watchFor(EntityField.Cve, "CVE-2026-0001").seed)
    }

    @Test
    fun `a country on the map opens and watches every spelling its stories used`() {
        val spelled = listOf("USA", "United States")
        assertEquals(
            FeedFilters(
                entities = SubscriptionFilters().with(FilterField.TargetCountries, spelled),
                published = PublishedRange.Between(from, NOW),
            ),
            storiesTargeting(spelled, from, NOW),
        )
        assertEquals(mapOf("target_countries" to spelled), watchTargeting(spelled).seed?.filters)
    }
}
