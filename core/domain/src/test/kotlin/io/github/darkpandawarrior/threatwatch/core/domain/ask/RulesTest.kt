package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val NOW = Instant.parse("2026-12-23T10:00:00Z")

internal fun options(vararg names: String) = names.map { FilterOption(it, it) }

internal val VOCABULARY =
    Vocabulary(
        sections =
            listOf(
                Section("ransomware_activity", "Ransomware Activity"),
                Section("notable_vulnerabilities", "Notable Vulnerabilities"),
                Section("third_party_supply_chain_risk", "Third-Party / Supply Chain Risk"),
            ),
        options =
            mapOf(
                FilterField.Actors to options("LockBit", "Qilin", "Volt Typhoon", "APT29"),
                FilterField.RansomwareFamilies to options("LockBit 3.0"),
                FilterField.TargetSectors to options("Healthcare", "Finance"),
                FilterField.TargetCountries to options("India", "United States"),
                FilterField.Techniques to options("T1486"),
            ),
    )

private fun read(words: String) = understandByRules(words, VOCABULARY, NOW, ZoneOffset.UTC)

class UnderstandByRulesTest {
    @Test
    fun aSentenceBecomesFilters() {
        val got = read("ransomware on hospitals in India this week")

        assertEquals(true, got.query.filters.ransomware)
        assertEquals(listOf("Healthcare"), got.query.filters.entities[FilterField.TargetSectors])
        assertEquals(listOf("India"), got.query.filters.entities[FilterField.TargetCountries])
        assertEquals(PublishedRange.Within(Duration.ofDays(7)), got.query.filters.published)
        assertEquals("", got.query.text)
        assertEquals(emptyList(), got.dropped)
        assertEquals(AskSource.Rules, got.source)
    }

    @Test
    fun namesOfSeveralWordsAndIdsAreKnown() {
        val got = read("Volt Typhoon and lockbit, T1486, cve-2026-1234, last 3 days")

        assertEquals(listOf("Volt Typhoon", "LockBit"), got.query.filters.entities[FilterField.Actors])
        assertEquals(listOf("T1486"), got.query.filters.entities[FilterField.Techniques])
        assertEquals(listOf("CVE-2026-1234"), got.query.filters.cves)
        assertEquals(PublishedRange.Within(Duration.ofDays(3)), got.query.filters.published)
    }

    @Test
    fun oneSectionIsTheFeedsSectionAndTwoAreCategories() {
        assertEquals("third_party_supply_chain_risk", read("supply chain").query.sectionKey)

        val two = read("vulnerabilities and supply chain")

        assertEquals(null, two.query.sectionKey)
        assertEquals(
            listOf("notable_vulnerabilities", "third_party_supply_chain_risk"),
            two.query.filters.entities[FilterField.Categories],
        )
    }

    @Test
    fun theLongestUnknownRunIsSearchedAndTheRestAreListed() {
        val got = read("credential stuffing against Finance airline")

        assertEquals("credential stuffing", got.query.text)
        assertEquals(listOf("airline"), got.dropped)
    }

    @Test
    fun whatCannotBeLeftOutIsDroppedNotIncluded() {
        val got = read("not ransomware, not in India, no phishing")

        assertEquals(false, got.query.filters.ransomware)
        assertTrue(got.query.filters.entities.isEmpty)
        assertEquals(listOf("not India", "not phishing"), got.dropped)
        assertEquals("", got.query.text)
    }

    @Test
    fun aNameTheServerDoesNotOfferIsNotAFilter() {
        val got = read("hospitals in Narnia")

        assertEquals(listOf("Healthcare"), got.query.filters.entities[FilterField.TargetSectors])
        assertEquals(emptyList(), got.query.filters.entities[FilterField.TargetCountries])
        assertEquals("Narnia", got.query.text)
    }

    @Test
    fun todayStartsAtMidnightAndMarkingsAreRead() {
        val got = read("tlp amber strict high confidence today")

        assertEquals(PublishedRange.Between(from = Instant.parse("2026-12-23T00:00:00Z")), got.query.filters.published)
        assertEquals(setOf(Tlp.AmberStrict), got.query.filters.tlp)
        assertEquals(1, got.query.filters.confidence.size)
        assertEquals("", got.query.text)
    }
}

class BriefByRulesTest {
    @Test
    fun itCountsAndNamesWhatStoriesShare() {
        val stories =
            listOf(
                story("a", actors = listOf("Qilin"), sectors = listOf("Healthcare"), ransomware = true),
                story("b", actors = listOf("qilin"), sectors = listOf("Healthcare")),
                story("c"),
            )

        val brief = briefByRules(stories)

        assertEquals("3 new stories, 1 of them about ransomware.", brief.lines[0].text)
        assertEquals(listOf("a", "b", "c"), brief.lines[0].storyKeys)
        assertEquals("Qilin is named in 2 of them.", brief.lines[1].text)
        assertEquals(listOf("a", "b"), brief.lines[1].storyKeys)
        assertEquals("Healthcare is the most named target sector, in 2.", brief.lines[2].text)
    }

    @Test
    fun aCountOfTheStoriesReadIsNeverGivenAsTheCountOfAll() {
        val read = listOf(story("a", actors = listOf("Qilin")), story("b", actors = listOf("Qilin")))

        val lines = briefByRules(read, total = 45).lines.map { it.text }

        assertEquals(listOf("45 new stories.", "Qilin is named in 2 of the 2 read."), lines)
    }

    @Test
    fun oneStoryIsNamedAndNoneSaysNothing() {
        assertEquals("1 new story: Title a", briefByRules(listOf(story("a"))).lines.single().text)
        assertEquals(emptyList(), briefByRules(emptyList()).lines)
    }

    @Test
    fun restrictedAndUnreadableMarkingsAreNotBriefable() {
        val allowed = Tlp.entries.filter { story("a", tlp = it).mayBeBriefed }

        assertEquals(listOf(Tlp.Clear, Tlp.Green, Tlp.Amber), allowed)
    }
}
