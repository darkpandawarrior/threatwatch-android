package io.github.darkpandawarrior.threatwatch.core.networkfake

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The server publishes a new story about every 45 seconds, counted from the first time it is used. */
class FakePublishingTest {
    private val h = Harness()

    @After
    fun tearDown() = h.close()

    private fun Resp.count() = json.getValue("count").jsonPrimitive.int

    private fun feed(vararg query: Pair<String, String>) = h.get("cyber-news", *query)

    private fun later(seconds: Long) {
        h.clock.advanceSeconds(seconds)
        h.refreshToken()
    }

    @Test
    fun `nothing is published until 45 seconds after first use, however long the server sat unused`() {
        later(3_600)
        val first = feed().count()
        later(44)
        assertEquals(first, feed().count())
        later(1)
        assertEquals(first + 1, feed().count())
    }

    @Test
    fun `a published story leads the feed and is found by search, its section and matches`() {
        val before = feed()
        val incidents = feed("section_key" to "incidents_and_breaches").count()
        val window = h.store.stories.filter { it.publishedAt < h.clock.now.minusSeconds(3_600 * 3) }.size
        later(45L * 10)

        val after = feed()
        assertEquals(before.count() + 10, after.count())
        val newest = h.store.stories.first()
        assertEquals(newest.key, after.items.first().s("activity_key"))
        assertTrue(before.items.none { it.s("activity_key") == newest.key })
        assertEquals(newest.key, feed("q" to newest.title).items.single().s("activity_key"))
        assertEquals(newest.title, h.get("cyber-news/${newest.key}").str("title"))
        assertTrue(feed("section_key" to "incidents_and_breaches").count() > incidents)
        val matches = h.get("news-subscriptions/${FakeSeed.ALL_SUBSCRIPTION_ID}/matches")
        assertEquals(after.count(), matches.count())
        assertEquals(window, h.store.stories.filter { it.publishedAt < h.clock.now.minusSeconds(3_600 * 3 + 450) }.size)
    }

    @Test
    fun `the same stories are published in the same order, and titles never repeat`() {
        fun titlesAfter(seconds: Long): List<String> {
            val other = Harness()
            return try {
                other.store.stories
                other.clock.advanceSeconds(seconds)
                other.store.stories.map { it.title }
            } finally {
                other.close()
            }
        }

        val all = titlesAfter(45L * 40)
        assertEquals(all, titlesAfter(45L * 40))
        assertEquals(all.size, all.toSet().size)
        assertEquals(all.drop(20), titlesAfter(45L * 20))
    }

    @Test
    fun `the three stories of the alert window do not change`() {
        fun window() =
            h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/windows/${FakeSeed.WINDOW_ID}/matches").items.map { it.toString() }
        val before = window()
        assertEquals(3, before.size)
        later(45L * 30)
        assertEquals(before, window())
    }
}
