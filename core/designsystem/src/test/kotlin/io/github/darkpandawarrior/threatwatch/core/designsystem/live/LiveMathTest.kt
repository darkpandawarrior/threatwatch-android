package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveMathTest {
    private val utc = ZoneOffset.UTC
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val london = ZoneId.of("Europe/London")

    private fun at(text: String) = Instant.parse(text)

    private fun local(
        text: String,
        zone: ZoneId,
    ) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test
    fun `midnight is at the top and noon at the bottom`() {
        assertEquals(0f, DialMath.dayFraction(at("2026-12-22T00:00:00Z"), utc))
        assertEquals(0.5f, DialMath.dayFraction(at("2026-12-22T12:00:00Z"), utc))
        assertEquals(-90f, DialMath.degrees(0f))
        assertEquals(90f, DialMath.degrees(0.5f))
        assertTrue(DialMath.dayFraction(at("2026-12-22T23:59:59Z"), utc) > 0.9999f)
    }

    @Test
    fun `one instant sits at the hour of the zone on screen`() {
        val instant = at("2026-12-22T18:30:00Z")
        assertEquals(18.5f / 24f, DialMath.dayFraction(instant, utc), 1e-5f)
        assertEquals(0f, DialMath.dayFraction(instant, kolkata), 1e-5f)
    }

    @Test
    fun `the face follows the wall clock over both clock changes`() {
        // Spring forward in London: 01:00 jumps to 02:00 on 28 March 2027.
        assertEquals(3f / 24f, DialMath.dayFraction(local("2027-03-28T03:00:00", london), london), 1e-5f)
        assertEquals(2f / 24f, DialMath.dayFraction(at("2027-03-28T01:00:00Z"), london), 1e-5f)
        // Fall back: 01:30 happens twice on 25 October 2026 and both are drawn at 01:30.
        assertEquals(1.5f / 24f, DialMath.dayFraction(at("2026-10-25T00:30:00Z"), london), 1e-5f)
        assertEquals(1.5f / 24f, DialMath.dayFraction(at("2026-10-25T01:30:00Z"), london), 1e-5f)
    }

    @Test
    fun `night runs from seven in the evening to six`() {
        assertTrue(DialMath.isNight(at("2026-12-22T19:00:00Z"), utc))
        assertTrue(DialMath.isNight(at("2026-12-22T05:59:59Z"), utc))
        assertFalse(DialMath.isNight(at("2026-12-22T06:00:00Z"), utc))
        assertFalse(DialMath.isNight(at("2026-12-22T18:59:59Z"), utc))
    }

    @Test
    fun `the face holds the last day only`() {
        val now = at("2026-12-22T12:00:00Z")
        assertTrue(DialMath.onFace(now, now))
        assertTrue(DialMath.onFace(now.minus(Duration.ofHours(23)), now))
        assertFalse(DialMath.onFace(now.minus(Duration.ofHours(24)), now))
        assertFalse(DialMath.onFace(now.plusSeconds(1), now))
        assertTrue(DialMath.markable(now.plus(Duration.ofHours(24)), now))
        assertFalse(DialMath.markable(now.plus(Duration.ofHours(25)), now))
        assertFalse(DialMath.markable(now, now))
    }

    @Test
    fun `only stories newer than what was shown arrive`() {
        val old = at("2026-12-22T10:00:00Z")
        val new = at("2026-12-22T11:00:00Z")
        val rows = listOf("new" to new, "old" to old, "older" to old.minusSeconds(60))
        assertEquals(emptySet(), DialMath.arrivals(null, rows))
        assertEquals(setOf("new"), DialMath.arrivals(old, rows))
        assertEquals(emptySet(), DialMath.arrivals(new, rows))
    }

    @Test
    fun `the time left counts down in whole seconds rounded up`() {
        val target = at("2026-12-22T18:00:00Z")
        assertEquals("05:09:00", TimeLeft.until(at("2026-12-22T12:51:00Z"), target).clock())
        assertEquals("00:00:01", TimeLeft.until(target.minusMillis(1), target).clock())
        assertEquals("00:00:00", TimeLeft.until(target, target).clock())
        assertEquals("00:00:00", TimeLeft.until(target.plusSeconds(30), target).clock())
        val week = TimeLeft.until(target.minus(Duration.ofDays(6).plusHours(2)), target)
        assertEquals(6L, week.days)
        assertEquals("02:00:00", week.clock())
    }

    @Test
    fun `the fire before is one cadence back on the wall clock`() {
        val daily = Cadence.Daily(LocalTime.of(18, 0))
        // The day London springs forward is 23 hours long.
        val next = local("2027-03-28T18:00:00", london)
        assertEquals(local("2027-03-27T18:00:00", london), previousFire(next, daily, london))
        assertEquals(Duration.ofHours(23), Duration.between(previousFire(next, daily, london), next))
        assertEquals(next.minus(Duration.ofHours(1)), previousFire(next, Cadence.Hourly(0), london))
        assertNull(previousFire(next, Cadence.Realtime, london))
    }

    @Test
    fun `the bar drains from full to empty`() {
        val previous = at("2026-12-21T18:00:00Z")
        val next = at("2026-12-22T18:00:00Z")
        assertEquals(1f, drainFraction(previous, previous, next))
        assertEquals(0.25f, drainFraction(at("2026-12-22T12:00:00Z"), previous, next))
        assertEquals(0f, drainFraction(next.plusSeconds(5), previous, next))
        assertEquals(1f, drainFraction(previous.minusSeconds(5), previous, next))
    }

    @Test
    fun `a counting number ends on the new value in both directions`() {
        assertEquals(10, countingValue(10, 20, 0f))
        assertEquals(15, countingValue(10, 20, 0.5f))
        assertEquals(20, countingValue(10, 20, 1f))
        assertEquals(3, countingValue(8, 3, 2f))
    }
}
