package io.github.darkpandawarrior.threatwatch.feature.story

import io.github.darkpandawarrior.threatwatch.core.testing.story
import org.junit.Test
import kotlin.test.assertEquals

class StorySectionsTest {
    private val tops = listOf(StorySection.Summary to -200, StorySection.HowItWorks to 30, StorySection.Source to 400)

    private fun current(
        atStart: Boolean = false,
        atEnd: Boolean = false,
        jumped: StorySection? = null,
        line: Int = 50,
    ) = currentSection(tops, line, atStart, atEnd, jumped)

    @Test
    fun `a full story has every section in reading order`() {
        assertEquals(StorySection.entries, inventedStory().sections())
    }

    @Test
    fun `actors, malware, CVEs and techniques are only under the indicators`() {
        val story = inventedStory()
        assertEquals(listOf("Qilin", "Qilin.B", "CVE-2026-0001", "T1486", "T1078"), story.indicators().map { it.text })
        val grouped = story.entityGroups().flatMap { it.second }.map { it.text }
        assertEquals(listOf("Rclone", "Northwind Systems") + story.products + listOf("Transportation", "India", "Germany"), grouped)
    }

    @Test
    fun `a story with no tools or targets has no such section`() {
        assertEquals(false, StorySection.Entities in story().sections())
    }

    @Test
    fun `a link without a source name still has a source section`() {
        assertEquals(true, StorySection.Source in story().copy(source = "").sections())
    }

    @Test
    fun `the current section is the last one that has reached the line`() {
        assertEquals(StorySection.HowItWorks, current())
        assertEquals(StorySection.Summary, current(line = 0))
    }

    @Test
    fun `above the first section the first one is current`() {
        assertEquals(StorySection.Summary, current(line = -500, atStart = true))
    }

    @Test
    fun `at the end the last section wins, unless the reader jumped to another one still on screen`() {
        assertEquals(StorySection.Source, current(atEnd = true))
        assertEquals(StorySection.HowItWorks, current(atEnd = true, jumped = StorySection.HowItWorks))
        assertEquals(StorySection.Source, current(atEnd = true, jumped = StorySection.Indicators))
    }

    @Test
    fun `a list too short to scroll keeps the top section until a jump`() {
        assertEquals(StorySection.HowItWorks, current(atStart = true, atEnd = true))
        assertEquals(StorySection.Source, current(atStart = true, atEnd = true, jumped = StorySection.Source))
    }

    @Test
    fun `nothing on screen means nothing is current`() {
        assertEquals(null, currentSection(emptyList(), 0, atStart = true, atEnd = true, jumped = null))
    }
}
