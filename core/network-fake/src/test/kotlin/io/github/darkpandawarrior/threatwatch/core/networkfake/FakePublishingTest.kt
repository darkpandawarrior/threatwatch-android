package io.github.darkpandawarrior.threatwatch.core.networkfake

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The server publishes a new story about every 45 seconds, counted from the first time it is used. */
class FakePublishingTest {
    private val h = Harness()

    @get:Rule
    val folder = TemporaryFolder()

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
    fun `asked to publish, it publishes one story now and the next one 45 seconds later`() {
        val before = feed().count()
        later(10)
        h.store.publishNow()

        assertEquals(before + 1, feed().count())
        assertEquals(h.clock.now, h.store.stories.first().publishedAt)
        later(44)
        assertEquals(before + 1, feed().count())
        later(1)
        assertEquals(before + 2, feed().count())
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
    fun `after a restart the server holds what it published and goes on from there`() {
        val log = folder.root.resolve("published")
        val clock = MutableClock()
        val first = Harness(clock, publishedLog = log)
        first.store.stories
        clock.advanceSeconds(45L * 10)
        val published = first.store.stories.take(10)
        first.close()

        clock.advanceSeconds(3_600)
        val second = Harness(clock, publishedLog = log)
        try {
            val atStart = second.store.stories
            assertTrue(atStart.containsAll(published), "same keys and the same times")
            assertEquals(published.first().title, second.get("cyber-news/${published.first().key}").str("title"))

            clock.advanceSeconds(45)
            val next = second.store.stories
            assertEquals(atStart.size + 1, next.size)
            assertTrue(atStart.none { it.key == next.first().key })
            assertEquals(clock.now, next.first().publishedAt)
        } finally {
            second.close()
        }
    }

    @Test
    fun `days after a restart the feed is still newest first`() {
        val log = folder.root.resolve("published")
        val clock = MutableClock()
        val first = Harness(clock, publishedLog = log)
        first.store.stories
        clock.advanceSeconds(45L * 5)
        first.store.stories
        first.close()

        clock.advanceSeconds(3L * 24 * 3_600)
        val second = Harness(clock, publishedLog = log)
        try {
            val times = second.store.stories.map { it.publishedAt }
            assertEquals(times.sortedDescending(), times)
        } finally {
            second.close()
        }
    }

    @Test
    fun `after the last story a new round starts with new keys and times`() {
        val seeded = h.store.stories
        later(45L * 56)
        val round = h.store.stories
        assertEquals(seeded.size + 56, round.size)

        later(45)
        val again = h.store.stories
        assertEquals(round.size + 1, again.size)
        assertEquals(h.clock.now, again.first().publishedAt)
        assertEquals(round[55].title, again.first().title, "the second round starts where the first did")
        later(45L * 55)
        val two = h.store.stories
        assertEquals(seeded.size + 112, two.size)
        assertEquals(two.size, two.map { it.key }.toSet().size)
        assertTrue(two.containsAll(seeded))
    }

    @Test
    fun `a server left alone overnight publishes one round at most, ending now`() {
        val seeded = h.store.stories
        later(10L * 3_600)
        val woken = h.store.stories
        assertEquals(seeded.size + 56, woken.size)
        assertEquals(h.clock.now, woken.first().publishedAt)
    }

    @Test
    fun `a damaged publishing record starts again instead of failing`() {
        val log = folder.root.resolve("published").apply { writeText("not a time\n") }
        val damaged = Harness(publishedLog = log)
        try {
            assertEquals(200, damaged.get("cyber-news").code)
        } finally {
            damaged.close()
        }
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
