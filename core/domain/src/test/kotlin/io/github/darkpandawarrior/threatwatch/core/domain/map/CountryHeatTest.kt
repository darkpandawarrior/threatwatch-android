package io.github.darkpandawarrior.threatwatch.core.domain.map

import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val BASE: Instant = Instant.parse("2026-12-20T00:00:00Z")

internal fun targeting(
    key: String,
    countries: List<String>,
    section: String = "Ransomware Activity",
    hours: Long = 0,
    actors: List<String> = emptyList(),
) = Story(
    activityKey = key,
    title = "Title $key",
    summary = "",
    source = "rss_feed",
    sourceUrl = null,
    tlp = Tlp.Clear,
    isRansomware = false,
    actorNames = actors,
    sectionLabel = section,
    malware = emptyList(),
    tools = emptyList(),
    techniques = emptyList(),
    cves = emptyList(),
    vendors = emptyList(),
    products = emptyList(),
    targetSectors = emptyList(),
    targetCountries = countries,
    publishedAt = BASE.plusSeconds(hours * 3_600),
    analystObservation = null,
    atAGlance = "",
    howTheAttackWorks = null,
    readTimeMinutes = 1,
)

class CountryHeatTest {
    @Test
    fun countsStoriesOncePerCountryMostFirst() {
        val heat =
            countryHeat(
                listOf(
                    targeting("a", listOf("India", "Japan")),
                    targeting("b", listOf("India", "india ", "IN")),
                    // The same story twice, as two pages of a moving list can hold it.
                    targeting("b", listOf("India")),
                ),
            )
        assertEquals(listOf("India" to 2, "Japan" to 1), heat.map { it.name to it.count })
    }

    @Test
    fun spellingsOfOneCountryMergeAndAreAllKept() {
        val heat = countryHeat(listOf(targeting("a", listOf("USA"), hours = 2), targeting("b", listOf("United States"))))
        assertEquals("USA", heat.single().name)
        assertEquals(listOf("USA", "United States"), heat.single().spellings)
        assertEquals(2, heat.single().count)
    }

    @Test
    fun aCountryIsFoundByAnySpellingOfItsName() {
        val heat = countryHeat(listOf(targeting("a", listOf("United States", "Europe"))))
        assertEquals("United States", heat.named("USA")?.name)
        assertEquals("Europe", heat.named("europe")?.name)
        assertNull(heat.named("France"))
    }

    @Test
    fun aNameWithNoPositionIsCountedAndSaysSo() {
        val heat = countryHeat(listOf(targeting("a", listOf("Europe", "France"))))
        assertNull(heat.first { it.name == "Europe" }.place)
        assertEquals("France", heat.first { it.name == "France" }.place?.name)
    }

    @Test
    fun theMainCategoryIsTheBiggestAndATieGoesToTheNewest() {
        val tied =
            countryHeat(
                listOf(
                    targeting("a", listOf("India"), "Ransomware Activity", hours = 1),
                    targeting("b", listOf("India"), "Incidents and Breaches", hours = 5),
                ),
            )
        assertEquals("Incidents and Breaches", tied.single().category)
        val more =
            countryHeat(
                listOf(
                    targeting("a", listOf("India"), "Ransomware Activity", hours = 1),
                    targeting("b", listOf("India"), "Incidents and Breaches", hours = 5),
                    targeting("c", listOf("India"), "Ransomware Activity", hours = 2),
                ),
            )
        assertEquals("Ransomware Activity", more.single().category)
        assertEquals("b", more.single().newest.activityKey)
    }

    @Test
    fun namesAreTheMostReportedForThatCountryOnly() {
        val heat =
            countryHeat(
                listOf(
                    targeting("a", listOf("India"), actors = listOf("Akira")),
                    targeting("b", listOf("India"), actors = listOf("Akira", "Qilin")),
                    targeting("c", listOf("Japan"), actors = listOf("Lazarus")),
                ),
            )
        assertEquals(listOf(ValueCount("Akira", 2), ValueCount("Qilin", 1)), heat.first { it.name == "India" }.actors)
    }

    @Test
    fun noCountriesGivesNothing() {
        assertTrue(countryHeat(listOf(targeting("a", emptyList()), targeting("b", listOf(" ")))).isEmpty())
    }
}
