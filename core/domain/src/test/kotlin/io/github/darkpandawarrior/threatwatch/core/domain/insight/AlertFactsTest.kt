package io.github.darkpandawarrior.threatwatch.core.domain.insight

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertFactsTest {
    @Test
    fun `reading time adds the known times`() {
        assertEquals(ReadingTime(minutes = 9, timed = 3, shown = 3, total = 3), readingTime(listOf(3, 3, 3), total = 3))
        assertEquals(ReadingTime(minutes = 8, timed = 2, shown = 3, total = 3), readingTime(listOf(3, 0, 5), total = 3))
        assertEquals(ReadingTime(minutes = 60, timed = 2, shown = 2, total = 2), readingTime(listOf(30, 30), total = 2))
        assertEquals(ReadingTime(minutes = 600, timed = 200, shown = 200, total = 250), readingTime(List(200) { 3 }, total = 250))
    }

    @Test
    fun `there is no reading time for one story or when none is known`() {
        assertNull(readingTime(listOf(0, 0), total = 2))
        assertNull(readingTime(listOf(4), total = 1))
        assertNull(readingTime(emptyList(), total = 0))
    }

    private val end = at("10:00:00")

    private fun at(time: String) = Instant.parse("2026-12-22T${time}Z")

    private fun age(now: Instant) = alertTiming(end, sentAt = null, now = now).age

    private fun sentAfter(sent: Instant?) = alertTiming(end, sent, now = at("14:00:00")).sentAfter

    @Test
    fun `age is how long ago the range ended`() {
        assertEquals(Duration.ofHours(3), age(at("13:00:00")))
        assertEquals(Duration.ofDays(7), age(end.plus(Duration.ofDays(7))))
        assertNull(age(end.plus(Duration.ofDays(7)).plusSeconds(1)))
    }

    @Test
    fun `a phone slightly behind reads as just now, and further behind is not believed`() {
        assertEquals(Duration.ZERO, age(at("09:59:00")))
        assertEquals(Duration.ZERO, age(at("09:58:00")))
        assertNull(age(at("09:57:59")))
        assertNull(age(at("09:50:00")))
    }

    @Test
    fun `a send is mentioned from five minutes after the range`() {
        assertNull(sentAfter(at("10:00:04")))
        assertNull(sentAfter(at("09:59:00")))
        assertNull(sentAfter(Instant.EPOCH))
        assertNull(sentAfter(null))
        assertNull(sentAfter(at("10:04:59")))
        assertEquals(Duration.ofMinutes(5), sentAfter(at("10:05:00")))
        assertEquals(Duration.ofMinutes(230), sentAfter(at("13:50:00")))
    }

    @Test
    fun `an unreadable end gives no age and no delay`() {
        assertEquals(AlertTiming(null, null), alertTiming(Instant.EPOCH, at("10:00:00"), at("13:00:00")))
    }
}
