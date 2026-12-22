package io.github.darkpandawarrior.threatwatch.core.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFiltersTest {
    private val picked =
        FeedFilters(
            ransomware = false,
            tlp = setOf(Tlp.Red, Tlp.Unknown),
            confidence = setOf(Confidence.High, Confidence.Low),
            published = PublishedRange.Within(Duration.ofHours(24)),
            entities = SubscriptionFilters().with(FilterField.Actors, listOf("Qilin", "Akira")),
            cves = listOf("CVE-2026-0001"),
        )

    @Test
    fun `the default narrows nothing and each removable value counts once`() {
        assertTrue(FeedFilters().isEmpty)
        assertEquals(8, picked.activeCount)
    }

    /** SavedStateHandle keeps it this way across process death. */
    @Test
    fun `it survives Java serialization unchanged`() {
        fun roundTrip(filters: FeedFilters): Any {
            val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).use { out -> out.writeObject(filters) } }
            return ObjectInputStream(ByteArrayInputStream(bytes.toByteArray())).use { it.readObject() }
        }
        assertEquals(picked, roundTrip(picked))
        assertEquals(FeedFilters(), roundTrip(FeedFilters()))
    }
}
