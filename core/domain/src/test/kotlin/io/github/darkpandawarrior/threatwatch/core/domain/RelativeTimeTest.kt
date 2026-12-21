package io.github.darkpandawarrior.threatwatch.core.domain

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class RelativeTimeTest {
    private val now = Instant.parse("2026-12-21T10:00:00Z")

    private fun until(d: Duration, paused: Boolean = false) = RelativeTime.untilFire(now, now + d, paused)

    @Test
    fun pausedWinsOverEverything() {
        assertEquals("Paused", RelativeTime.untilFire(now, now + Duration.ofHours(1), true))
        assertEquals("Paused", RelativeTime.untilFire(now, null, true))
        assertEquals("Paused", RelativeTime.untilFire(now, now - Duration.ofHours(1), true))
    }

    @Test
    fun nullFireAtIsOnDemand() = assertEquals("Fires on demand", RelativeTime.untilFire(now, null, false))

    @Test
    fun pastAndExactNowAreDueNow() {
        assertEquals("Due now", until(Duration.ofSeconds(-30)))
        assertEquals("Due now", until(Duration.ZERO))
        assertEquals("Due now", until(Duration.ofDays(-2)))
    }

    @Test
    fun underAMinute() {
        assertEquals("in <1m", until(Duration.ofSeconds(1)))
        assertEquals("in <1m", until(Duration.ofSeconds(59)))
    }

    @Test
    fun minuteBoundary() {
        assertEquals("in 1m", until(Duration.ofSeconds(60)))
        assertEquals("in 1m", until(Duration.ofSeconds(119)))
        assertEquals("in 2m", until(Duration.ofSeconds(120)))
    }

    @Test
    fun minutes() {
        assertEquals("in 45m", until(Duration.ofMinutes(45)))
        assertEquals("in 59m", until(Duration.ofMinutes(59)))
        assertEquals("in 59m", until(Duration.ofSeconds(59 * 60 + 59)))
    }

    @Test
    fun hoursAndMinutes() {
        assertEquals("in 1h", until(Duration.ofMinutes(60)))
        assertEquals("in 3h 12m", until(Duration.ofHours(3).plusMinutes(12)))
        assertEquals("in 2h", until(Duration.ofHours(2)))
        assertEquals("in 23h 59m", until(Duration.ofHours(23).plusMinutes(59)))
    }

    @Test
    fun dayBoundary() {
        assertEquals("in 1d", until(Duration.ofHours(24)))
        assertEquals("in 1d 1h", until(Duration.ofHours(25)))
    }

    @Test
    fun daysAndHoursDropMinutes() {
        assertEquals("in 3d 4h", until(Duration.ofDays(3).plusHours(4)))
        assertEquals("in 3d 4h", until(Duration.ofDays(3).plusHours(4).plusMinutes(30)))
        assertEquals("in 3d", until(Duration.ofDays(3).plusMinutes(30)))
    }
}

class RelativeTimeAgoTest {
    private val now = java.time.Instant.parse("2026-12-22T12:00:00Z")

    private fun ago(minutesBack: Long) = RelativeTime.ago(now, now.minusSeconds(minutesBack * 60), java.time.ZoneOffset.UTC)

    @Test
    fun `reads in the largest whole unit and rounds down`() {
        assertEquals("just now", ago(0))
        assertEquals("12m ago", ago(12))
        assertEquals("1h ago", ago(119))
        assertEquals("23h ago", ago(23 * 60 + 59))
        assertEquals("2d ago", ago(2 * 24 * 60 + 5))
    }

    @Test
    fun `past a week it is the date, and the future is just now`() {
        assertEquals("15 Dec", ago(7 * 24 * 60))
        assertEquals("just now", RelativeTime.ago(now, now.plusSeconds(600), java.time.ZoneOffset.UTC))
    }
}
