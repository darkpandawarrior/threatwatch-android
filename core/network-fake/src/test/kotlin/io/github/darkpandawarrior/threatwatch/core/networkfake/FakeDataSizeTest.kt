package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals

class FakeDataSizeTest {
    private val harness = Harness()

    @After
    fun close() = harness.close()

    private fun size(
        stories: Int,
        subscriptions: Int,
    ) = harness.backend.update { it.copy(storyCount = stories, subscriptionCount = subscriptions) }

    private fun count(path: String) = harness.get(path, "limit" to "1").json.getValue("count").toString().toInt()

    @Test
    fun `the server holds as many stories and subscriptions as asked, with no key twice`() {
        val newest = harness.get("cyber-news", "limit" to "50").items.map { it.s("activity_key") }
        size(10_000, 500)

        assertEquals(10_000, count("cyber-news"))
        assertEquals(10_000, harness.store.stories.map { it.key }.toSet().size)
        assertEquals(newest, harness.get("cyber-news", "limit" to "50").items.map { it.s("activity_key") })
        assertEquals(500, count("news-subscriptions"))

        size(BackendConfig.SEEDED_STORIES, BackendConfig.SEEDED_SUBSCRIPTIONS)
        assertEquals(80, count("cyber-news"))
        assertEquals(3, count("news-subscriptions"))
    }
}
