package io.github.darkpandawarrior.threatwatch.core.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelTest {
    @Test
    fun tlpParsesCaseInsensitively() {
        assertEquals(Tlp.Clear, Tlp.parse("Clear"))
        assertEquals(Tlp.Clear, Tlp.parse("CLEAR"))
        assertEquals(Tlp.Green, Tlp.parse("green"))
        assertEquals(Tlp.Amber, Tlp.parse("AMBER"))
        assertEquals(Tlp.Red, Tlp.parse("rEd"))
    }

    @Test
    fun tlpAmberStrictToleratesSeparators() {
        assertEquals(Tlp.AmberStrict, Tlp.parse("AMBER+STRICT"))
        assertEquals(Tlp.AmberStrict, Tlp.parse("amber-strict"))
        assertEquals(Tlp.AmberStrict, Tlp.parse("Amber Strict"))
        assertEquals(Tlp.AmberStrict, Tlp.parse("amber_strict"))
    }

    @Test
    fun tlpUnrecognisedOrMissingIsUnknown() {
        assertEquals(Tlp.Unknown, Tlp.parse(null))
        assertEquals(Tlp.Unknown, Tlp.parse(""))
        assertEquals(Tlp.Unknown, Tlp.parse("purple"))
    }

    @Test
    fun filterFieldWireNamesAreTheNineApiFields() {
        assertEquals(
            listOf(
                "categories", "actors", "ransomware_families", "products", "vendors",
                "tools", "techniques", "target_sectors", "target_countries",
            ),
            FilterField.entries.map { it.wireName },
        )
        assertEquals(FilterField.TargetSectors, FilterField.fromWireName("target_sectors"))
        assertNull(FilterField.fromWireName("nope"))
    }

    @Test
    fun filtersIsEmptyIgnoresEmptyLists() {
        assertTrue(SubscriptionFilters().isEmpty)
        assertTrue(SubscriptionFilters(mapOf(FilterField.Actors to emptyList())).isEmpty)
        assertFalse(SubscriptionFilters(mapOf(FilterField.Actors to listOf("LockBit"))).isEmpty)
    }

    @Test
    fun filtersGetReturnsEmptyForAbsentField() {
        val f = SubscriptionFilters(mapOf(FilterField.Vendors to listOf("Fortinet")))
        assertEquals(listOf("Fortinet"), f[FilterField.Vendors])
        assertEquals(emptyList(), f[FilterField.Tools])
    }

    @Test
    fun filtersWithReplacesAndRemoves() {
        val f = SubscriptionFilters().with(FilterField.Tools, listOf("Cobalt Strike"))
        assertEquals(listOf("Cobalt Strike"), f[FilterField.Tools])
        assertTrue(f.with(FilterField.Tools, emptyList()).isEmpty)
    }

    @Test
    fun outcomeMapAndFold() {
        val ok: Outcome<Int> = Outcome.Success(2)
        val bad: Outcome<Int> = Outcome.Failure(DataError.NotFound)
        assertEquals(4, ok.map { it * 2 }.getOrNull())
        assertEquals(DataError.NotFound, bad.map { it * 2 }.errorOrNull())
        assertEquals("ok", ok.fold({ "ok" }, { "bad" }))
        assertEquals("bad", bad.fold({ "ok" }, { "bad" }))
    }

    @Test
    fun storyToCardKeepsCardFields() {
        val at = Instant.parse("2026-10-23T13:32:00Z")
        val story =
            Story(
                activityKey = "k", title = "t", summary = "s", source = "rss_feed", sourceUrl = null,
                tlp = Tlp.Clear, isRansomware = true, actorNames = emptyList(), sectionLabel = "Incidents",
                malware = emptyList(), tools = emptyList(), techniques = emptyList(), cves = emptyList(),
                vendors = emptyList(), products = emptyList(), targetSectors = emptyList(),
                targetCountries = emptyList(), publishedAt = at, analystObservation = null,
                atAGlance = "glance", howTheAttackWorks = null, readTimeMinutes = 3,
            )
        assertEquals(StoryCard("k", "t", "glance", at, "Incidents", 3), story.toCard())
    }

    @Test
    fun deviceIsActiveUntilRevoked() {
        val d = NotificationDevice("1", DevicePlatform.Android, null, null)
        assertTrue(d.isActive)
        assertFalse(d.copy(revokedAt = Instant.EPOCH).isActive)
    }
}
