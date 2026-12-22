package io.github.darkpandawarrior.threatwatch.core.model

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedFiltersCodecTest {
    private val everything =
        FeedFilters(
            ransomware = true,
            tlp = setOf(Tlp.Red, Tlp.Clear),
            confidence = setOf(Confidence.Low, Confidence.High),
            published = PublishedRange.Within(Duration.ofHours(24)),
            entities =
                SubscriptionFilters()
                    .with(FilterField.Actors, listOf("Qilin", "Akira"))
                    .with(FilterField.Categories, listOf("ransomware_activity")),
            cves = listOf("CVE-2026-0001"),
        )

    private fun assertRoundTrips(filters: FeedFilters) = assertEquals(filters, FeedFiltersCodec.decode(FeedFiltersCodec.encode(filters)))

    @Test
    fun `every field comes back as it went in`() {
        assertRoundTrips(FeedFilters())
        assertRoundTrips(everything)
        assertRoundTrips(FeedFilters(ransomware = false))
    }

    @Test
    fun `both kinds of date range come back, open ends included`() {
        val from = Instant.parse("2026-12-15T03:30:00Z")
        val to = Instant.parse("2026-12-22T03:30:00Z")
        listOf(
            PublishedRange.Between(from, to),
            PublishedRange.Between(from = from),
            PublishedRange.Between(to = to),
            PublishedRange.Between(),
        ).forEach { assertRoundTrips(FeedFilters(published = it)) }
    }

    @Test
    fun `equal filters give the same string whatever order they were picked in`() {
        val other =
            everything.copy(
                tlp = setOf(Tlp.Clear, Tlp.Red),
                confidence = setOf(Confidence.High, Confidence.Low),
                entities =
                    SubscriptionFilters()
                        .with(FilterField.Categories, listOf("ransomware_activity"))
                        .with(FilterField.Actors, listOf("Qilin", "Akira")),
            )
        assertEquals(FeedFiltersCodec.encode(everything), FeedFiltersCodec.encode(other))
    }

    @Test
    fun `a string it did not write does not decode`() {
        listOf(
            "",
            "Akira",
            "{",
            """{"tlp":["Purple"]}""",
            """{"entities":{"colour":["red"]}}""",
            """{"within":"yesterday"}""",
            """{"unknown":1}""",
        ).forEach { assertNull(it, FeedFiltersCodec.decode(it)) }
    }
}
