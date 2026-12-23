package io.github.darkpandawarrior.threatwatch.core.domain.map

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReplayTest {
    private val from = Instant.parse("2026-12-20T00:00:00Z")
    private val week = Duration.ofDays(7)

    private fun replay(
        vararg hours: Long,
        length: Duration = week,
    ) = Replay(hours.map { targeting("s$it", listOf("India"), hours = it) }, from, from + length)

    @Test
    fun storiesShowInTheOrderTheyCame() {
        val replay = replay(100, 1, 30)
        assertEquals(listOf("s1", "s30", "s100"), replay.stories.map { it.activityKey })
        assertEquals(0, replay.shownAt(0f))
        assertEquals(1, replay.shownAt(2f / 168))
        assertEquals(2, replay.shownAt(0.5f))
        assertEquals(3, replay.shownAt(1f))
    }

    @Test
    fun theEndShowsAStoryPublishedAtTheVeryEndOrAfter() {
        assertEquals(2, replay(168, 169).shownAt(1f))
    }

    @Test
    fun anEmptyWindowPlays() {
        val replay = Replay(emptyList(), from, from + week)
        assertEquals(0, replay.shownAt(0.5f))
        assertEquals(7, replay.histogram(7).size)
    }

    @Test
    fun theHistogramPutsEachStoryInItsSlice() {
        val bins = replay(0, 25, 26, 168).histogram(7)
        assertEquals(listOf(1, 2, 0, 0, 0, 0, 1), bins.map { it.size })
    }

    @Test
    fun aWeekStepsInDaysAndADayInHours() {
        val days = replay(1)
        assertEquals(days.stepAt(0f, ZoneOffset.UTC), days.stepAt(23f / 168, ZoneOffset.UTC))
        assertNotEquals(days.stepAt(23f / 168, ZoneOffset.UTC), days.stepAt(25f / 168, ZoneOffset.UTC))
        assertEquals(1f / 7, days.stepSize, 0.0001f)

        val hours = replay(1, length = Duration.ofHours(24))
        assertNotEquals(hours.stepAt(0f, ZoneOffset.UTC), hours.stepAt(1.5f / 24, ZoneOffset.UTC))
        assertEquals(1f / 24, hours.stepSize, 0.0001f)
    }
}
