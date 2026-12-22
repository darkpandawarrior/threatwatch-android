package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals

class ArrivalsTest {
    private val start = Instant.parse("2026-12-22T12:00:00Z")

    private fun story(
        key: String,
        second: Long,
    ) = key to start.plusSeconds(second)

    @Test
    fun `the first list arrives nowhere and later stories stay arrived`() {
        val arrivals = Arrivals()
        assertEquals(emptySet(), arrivals.next(emptyList()))
        assertEquals(emptySet(), arrivals.next(listOf(story("a", 1))))
        assertEquals(setOf("b"), arrivals.next(listOf(story("b", 2), story("a", 1))))
        assertEquals(setOf("b"), arrivals.next(listOf(story("b", 2), story("a", 1), story("older", 0))))
        assertEquals(setOf("b", "c"), arrivals.next(listOf(story("c", 3), story("b", 2))))
    }
}
