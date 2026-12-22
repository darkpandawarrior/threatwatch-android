package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.widget.WidgetBody
import io.github.darkpandawarrior.threatwatch.widget.WidgetRow
import io.github.darkpandawarrior.threatwatch.widget.widgetBody
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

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
        val rows = assertIs<WidgetBody.Stories>(widgetBody(locked = false, (1..5).map(::card), now)).rows
        assertEquals(listOf("k1", "k2", "k3"), rows.map { it.activityKey })
        assertEquals(WidgetRow("k1", "Title 1", "Ransomware", "1h ago"), rows.first())
    }

    @Test
    fun `no headline is shown while app lock is on`() {
        assertEquals(WidgetBody.Locked, widgetBody(locked = true, (1..5).map(::card), now))
    }

    @Test
    fun `never refreshed and nothing allowed say different things`() {
        assertEquals(WidgetBody.NotLoaded, widgetBody(locked = false, null, now))
        assertEquals(WidgetBody.NoneAllowed, widgetBody(locked = false, emptyList(), now))
    }

    @Test
    fun `a signed-out reader sees no headline and is not told one is coming`() {
        assertEquals(WidgetBody.SignedOut, widgetBody(locked = false, null, now, signedOut = true))
        assertEquals(WidgetBody.SignedOut, widgetBody(locked = false, (1..5).map(::card), now, signedOut = true))
    }
}
