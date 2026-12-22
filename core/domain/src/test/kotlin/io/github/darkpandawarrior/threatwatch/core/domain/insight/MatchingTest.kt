package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchingTest {
    private val labels =
        mapOf("ransomware_activity" to "Ransomware Activity", "incidents_and_breaches" to "Incidents and Breaches")
    private val twoCategoriesAndHealthcare =
        SubscriptionFilters()
            .with(FilterField.Categories, listOf("ransomware_activity", "incidents_and_breaches"))
            .with(FilterField.TargetSectors, listOf("Healthcare"))
    private val lockBit = SubscriptionFilters().with(FilterField.Actors, listOf("LockBit"))

    private val category = FieldMatch(FilterField.Categories, listOf("Incidents and Breaches"))

    @Test
    fun `fits on the category and the shared sector only, in the story's spelling`() {
        val result = matchStory(story(sectors = listOf("healthcare", "Finance")), twoCategoriesAndHealthcare, labels)
        assertEquals(MatchResult.Fits(listOf(category, FieldMatch(FilterField.TargetSectors, listOf("healthcare")))), result)
    }

    @Test
    fun `another sector does not fit`() {
        val result = matchStory(story(sectors = listOf("Finance")), twoCategoriesAndHealthcare, labels)
        assertEquals(MatchResult.DoesNotFit, result)
    }

    @Test
    fun `without section labels the category is unknown`() {
        val result = matchStory(story(sectors = listOf("Healthcare")), twoCategoriesAndHealthcare, null)
        assertEquals(MatchResult.Unknown(listOf(FieldMatch(FilterField.TargetSectors, listOf("Healthcare")))), result)
    }

    @Test
    fun `a checked field with nothing shared does not fit, whatever is unknown`() {
        val result = matchStory(story(sectors = listOf("Finance")), twoCategoriesAndHealthcare, null)
        assertEquals(MatchResult.DoesNotFit, result)
    }

    @Test
    fun `only the shared actor is reported`() {
        val result = matchStory(story(actors = listOf("Akira", "LOCKBIT")), lockBit, null)
        assertEquals(MatchResult.Fits(listOf(FieldMatch(FilterField.Actors, listOf("LOCKBIT")))), result)
    }

    @Test
    fun `a malware name never satisfies an actor filter`() {
        assertEquals(MatchResult.DoesNotFit, matchStory(story(malware = listOf("LockBit 3.0")), lockBit, null))
    }

    @Test
    fun `no filter fits with nothing to show`() {
        assertEquals(MatchResult.Fits(emptyList()), matchStory(story(), SubscriptionFilters(), null))
    }

    @Test
    fun `a section the labels do not know is unknown`() {
        val result = matchStory(story(section = "Policy"), twoCategoriesAndHealthcare.with(FilterField.TargetSectors, emptyList()), labels)
        assertEquals(MatchResult.Unknown(emptyList()), result)
    }

    @Test
    fun `another known section does not fit`() {
        val onlyRansomware = SubscriptionFilters().with(FilterField.Categories, listOf("ransomware_activity"))
        assertEquals(MatchResult.DoesNotFit, matchStory(story(), onlyRansomware, labels))
    }

    @Test
    fun `a label shared by two sections is settled only when both or neither are picked`() {
        val shared = mapOf("a" to "Advisories", "b" to "Advisories", "c" to "Policy")
        fun match(vararg keys: String) =
            matchStory(story(section = "Advisories"), SubscriptionFilters().with(FilterField.Categories, keys.toList()), shared)

        assertEquals(MatchResult.Unknown(emptyList()), match("a"))
        assertEquals(MatchResult.Fits(listOf(FieldMatch(FilterField.Categories, listOf("Advisories")))), match("a", "b"))
        assertEquals(MatchResult.DoesNotFit, match("c"))
    }
}
