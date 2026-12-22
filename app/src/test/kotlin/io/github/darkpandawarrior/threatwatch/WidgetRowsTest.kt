package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.widget.WidgetRow
import io.github.darkpandawarrior.threatwatch.widget.widgetRows
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class WidgetRowsTest {
    private val now = Instant.parse("2026-12-22T12:00:00Z")

    private fun card(n: Int) =
        StoryCard(
            activityKey = "k$n",
            title = "Title $n",
            atAGlance = "",
            publishedAt = now.minusSeconds(3600L * n),
            sectionLabel = "Ransomware",
            readTimeMinutes = 3,
        )

    @Test
    fun `only the first three stories are shown, in order, with their age`() {
        val rows = widgetRows((1..5).map(::card), now)
        assertEquals(listOf("k1", "k2", "k3"), rows.map { it.activityKey })
        assertEquals(WidgetRow("k1", "Title 1", "Ransomware", "1h ago"), rows.first())
    }

    @Test
    fun `an empty saved feed is an empty widget, not an error`() {
        assertEquals(emptyList(), widgetRows(emptyList(), now))
    }
}
