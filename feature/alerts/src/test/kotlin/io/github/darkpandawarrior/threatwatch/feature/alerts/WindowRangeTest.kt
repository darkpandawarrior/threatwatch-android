package io.github.darkpandawarrior.threatwatch.feature.alerts

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowRangeTest {
    private val start = Instant.parse("2026-12-22T03:30:00Z")
    private val end = Instant.parse("2026-12-22T09:30:00Z")

    @Test
    fun `a same-day window is shown once with both times and the zone`() {
        assertEquals("22 Dec, 09:00 to 15:00 IST", formatWindowRange(start, end, ZoneId.of("Asia/Kolkata"), Locale.ENGLISH))
    }

    @Test
    fun `a window that crosses midnight names both days`() {
        val s = Instant.parse("2026-12-21T16:00:00Z")
        val e = Instant.parse("2026-12-22T02:00:00Z")
        assertEquals("21 Dec 21:30 to 22 Dec 07:30 IST", formatWindowRange(s, e, ZoneId.of("Asia/Kolkata"), Locale.ENGLISH))
        assertEquals("21 Dec 16:00 to 22 Dec 02:00 UTC", formatWindowRange(s, e, ZoneId.of("UTC"), Locale.ENGLISH))
    }

    @Test
    fun `timeline position is the fraction of the window, null outside it`() {
        assertEquals(0f, timelinePosition(start, end, start))
        assertEquals(1f, timelinePosition(start, end, end))
        assertEquals(0.5f, timelinePosition(start, end, Instant.parse("2026-12-22T06:30:00Z")))
        assertNull(timelinePosition(start, end, start.minusSeconds(1)))
        assertNull(timelinePosition(start, end, end.plusSeconds(1)))
        assertEquals(0f, timelinePosition(start, start, start))
    }

    @Test
    fun `a short name wins when the platform has one`() =
        assertEquals("IST", zoneLabel("IST", "India Standard Time", "GMT+05:30", "Asia/Kolkata"))

    @Test
    fun `an offset in place of a short name falls through to the full name`() =
        assertEquals("India Standard Time", zoneLabel("GMT+05:30", "India Standard Time", "GMT+05:30", "Asia/Kolkata"))

    @Test
    fun `with no name at all the offset is used`() =
        assertEquals("+05:30", zoneLabel("GMT+05:30", "GMT+05:30", "+05:30", "Asia/Kolkata"))

    @Test
    fun `UTC stays UTC`() = assertEquals("UTC", zoneLabel("UTC", "Coordinated Universal Time", "Z", "UTC"))

    @Test
    fun `summer time is not labelled with the winter name`() {
        val s = Instant.parse("2026-12-21T22:00:00Z")
        val e = Instant.parse("2026-12-22T04:00:00Z")
        assertEquals("22 Dec, 09:00 to 15:00 AEDT", formatWindowRange(s, e, ZoneId.of("Australia/Sydney"), Locale.ENGLISH))
    }
}
