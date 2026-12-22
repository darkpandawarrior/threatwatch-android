package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.launch.LaunchLinks
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LaunchLinksTest {
    @Test
    fun `every target round trips through its link`() {
        listOf(LaunchTarget.Search, LaunchTarget.NewSubscription, LaunchTarget.Subscriptions, LaunchTarget.Story("a1-B_2.c~3"), LaunchTarget.Story("source_campaign_shadow:srcdoc_rss_feed_0123456789abcdef01234567")).forEach {
            assertEquals(it, LaunchLinks.fromUri(LaunchLinks.uri(it)))
        }
    }

    @Test
    fun `anything off the whitelist opens nothing`() {
        listOf(
            null,
            "",
            "threatwatch://open/",
            "threatwatch://open/Search",
            "threatwatch://open/search/extra",
            "threatwatch://open/story/",
            "threatwatch://open/story/a b",
            "threatwatch://open/story/../etc",
            "threatwatch://open/story/a/b",
            "threatwatch://open/story/a?x=1",
            "threatwatch://open/story/${"k".repeat(129)}",
            "threatwatch://alerts/search",
            "https://open/search",
            "threatwatch://evil/search",
        ).forEach { assertNull(LaunchLinks.fromUri(it), "$it") }
    }

    @Test
    fun `a story key of exactly 128 safe characters is accepted`() {
        assertEquals(LaunchTarget.Story("k".repeat(128)), LaunchLinks.fromUri("threatwatch://open/story/${"k".repeat(128)}"))
    }
}
