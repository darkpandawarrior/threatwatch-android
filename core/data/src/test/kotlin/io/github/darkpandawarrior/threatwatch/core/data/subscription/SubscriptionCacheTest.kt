package io.github.darkpandawarrior.threatwatch.core.data.subscription

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SubscriptionCacheTest {
    private val cache = SubscriptionCache()

    @Test
    fun `newer wins, older is ignored, equal replaces`() {
        cache.put(model("a", paused = true, updatedAt = "2026-10-24T00:00:00Z"))
        cache.put(model("a", paused = false, updatedAt = "2026-10-23T00:00:00Z"))
        assertEquals(true, cache["a"]?.isPaused, "a slow older page must not undo a newer patch")
        cache.put(model("a", paused = false, updatedAt = "2026-10-24T00:00:00Z"))
        assertEquals(false, cache["a"]?.isPaused)
        cache.put(model("a", paused = true, updatedAt = "2026-10-25T00:00:00Z"))
        assertEquals(true, cache["a"]?.isPaused)
    }

    @Test
    fun `putAll and remove`() {
        cache.putAll(listOf(model("a"), model("b")))
        assertEquals(setOf("a", "b"), cache.state.value.keys)
        cache.remove("a")
        assertNull(cache["a"])
    }

    @Test
    fun `observe emits only when that subscription changes`() =
        runTest {
            cache.put(model("a"))
            cache.observe("a").test {
                assertEquals("a", awaitItem()?.id)
                cache.put(model("b"))
                cache.put(model("a", paused = true, updatedAt = "2026-10-24T00:00:00Z"))
                assertEquals(true, awaitItem()?.isPaused)
                cache.remove("a")
                assertNull(awaitItem())
            }
        }
}
