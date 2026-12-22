package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeSeed
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A match tapped on a subscription's own screen is read as that subscription's match, not as a feed story. */
class MatchOpensStoryTest : RealAppTest("Subscriptions") {
    @Test
    fun `a tap on a match opens the story through the matches endpoint`() {
        tap(hasText("Incident alert"))
        val match = hasText(STORY) and hasClickAction()
        await(match)
        val mark = lastRequest()

        tap(match)

        await(hasText("Fits \"Incident alert\": Category Incidents and Breaches"))
        val asked = requestsSince(mark).map { it.url.substringAfter("/api/v1/") to it.status }
        val matched = asked.filter { it.first.startsWith("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/matches/") }
        assertEquals(listOf<Int?>(200), matched.map { it.second }, "asked: $asked")
        assertTrue(asked.none { it.first.startsWith("cyber-news/") && it.first != "cyber-news/sections" }, "asked: $asked")
    }

    private companion object {
        const val STORY = "Ransomware group claims breach of regional hospital network"
    }
}
