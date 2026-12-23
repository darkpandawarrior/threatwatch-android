package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class MatchActivityTest {
    private fun card(at: String) = StoryCard(at, at, "", Instant.parse(at), "Ransomware", 1)

    private val today = LocalDate.parse("2026-12-23")

    @Test
    fun `stories are counted by the day of the reader's zone, oldest first`() {
        val sample =
            CardSample(
                listOf(
                    card("2026-12-23T01:00:00Z"),
                    // Already the 23rd in Kolkata.
                    card("2026-12-22T20:00:00Z"),
                    card("2026-12-10T10:00:00Z"),
                    // A day before the window.
                    card("2026-12-09T10:00:00Z"),
                ),
                serverCount = 9,
            )

        val activity = matchActivity(sample, today, ZoneId.of("Asia/Kolkata"))

        assertEquals(ACTIVITY_DAYS, activity.counts.size)
        assertEquals(1, activity.counts.first())
        assertEquals(2, activity.counts.last())
        assertEquals(3, activity.counts.sum())
        assertEquals(LocalDate.parse("2026-12-10"), activity.day(0))
        assertEquals(4, activity.counted)
        assertEquals(9, activity.total)
    }
}
