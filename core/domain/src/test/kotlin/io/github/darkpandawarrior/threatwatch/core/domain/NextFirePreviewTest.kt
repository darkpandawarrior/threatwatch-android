package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextFirePreviewTest {
    private val nine = LocalTime.of(9, 0)

    private fun next(c: Cadence, now: String, zone: java.time.ZoneId = kolkata) =
        NextFirePreview.next(c, zone, Instant.parse(now))

    private fun at(s: String) = Instant.parse(s)

    @Test
    fun realtimeHasNoEstimate() = assertNull(next(Cadence.Realtime, "2026-12-21T10:00:00Z"))

    // Kolkata is UTC+05:30 with no DST, so 09:00 local is 03:30Z.

    @Test
    fun hourlyKolkataWithinSameLocalHour() {
        // 15:30 local; :45 later this hour is 15:45 local = 10:15Z
        assertEquals(at("2026-12-21T10:15:00Z"), next(Cadence.Hourly(45), "2026-12-21T10:00:00Z"))
    }

    @Test
    fun hourlyKolkataRollsToNextHour() {
        // 15:30 local; :15 has passed, so 16:15 local = 10:45Z
        assertEquals(at("2026-12-21T10:45:00Z"), next(Cadence.Hourly(15), "2026-12-21T10:00:00Z"))
    }

    @Test
    fun hourlyExactlyOnTheMinuteMovesToNextHour() {
        assertEquals(at("2026-12-21T11:45:00Z"), next(Cadence.Hourly(15), "2026-12-21T10:45:00Z"))
    }

    @Test
    fun dailyKolkataLaterToday() {
        assertEquals(at("2026-12-21T03:30:00Z"), next(Cadence.Daily(nine), "2026-12-21T00:00:00Z"))
    }

    @Test
    fun dailyKolkataExactlyNowMovesToTomorrow() {
        assertEquals(at("2026-12-22T03:30:00Z"), next(Cadence.Daily(nine), "2026-12-21T03:30:00Z"))
    }

    @Test
    fun dailyUsesLocalDateNotUtcDate() {
        // 22:00Z on the 21st is already 03:30 local on the 22nd, so 09:00 local on the 22nd is next
        assertEquals(at("2026-12-22T03:30:00Z"), next(Cadence.Daily(nine), "2026-12-21T22:00:00Z"))
    }

    @Test
    fun weeklyLaterTheSameDay() {
        // 2026-12-21 is a Monday
        assertEquals(
            at("2026-12-21T03:30:00Z"),
            next(Cadence.Weekly(nine, DayOfWeek.MONDAY), "2026-12-21T03:00:00Z"),
        )
    }

    @Test
    fun weeklyAfterTodaysSlotWaitsAWeek() {
        assertEquals(
            at("2026-12-28T03:30:00Z"),
            next(Cadence.Weekly(nine, DayOfWeek.MONDAY), "2026-12-21T04:00:00Z"),
        )
    }

    @Test
    fun weeklyLaterInTheWeek() {
        assertEquals(
            at("2026-12-25T03:30:00Z"),
            next(Cadence.Weekly(nine, DayOfWeek.FRIDAY), "2026-12-21T04:00:00Z"),
        )
    }

    @Test
    fun monthlyThisMonthThenNext() {
        val c = Cadence.Monthly(nine, 28)
        assertEquals(at("2026-12-28T03:30:00Z"), next(c, "2026-12-21T04:00:00Z"))
        assertEquals(at("2027-01-28T03:30:00Z"), next(c, "2026-12-28T04:00:00Z"))
    }

    @Test
    fun monthlyDay28AfterShortMonthEnd() {
        val c = Cadence.Monthly(nine, 28)
        // Jan 31 -> Feb 28 exists in every year
        assertEquals(at("2027-02-28T03:30:00Z"), next(c, "2027-01-31T10:00:00Z"))
        // after the 28th of February comes 28 March
        assertEquals(at("2027-03-28T03:30:00Z"), next(c, "2027-02-28T10:00:00Z"))
    }

    @Test
    fun monthlyRollsOverTheYear() {
        assertEquals(
            at("2027-01-05T03:30:00Z"),
            next(Cadence.Monthly(nine, 5), "2026-12-21T04:00:00Z"),
        )
    }

    @Test
    fun yearlyThisYearThenNext() {
        val c = Cadence.Yearly(nine, 5, Month.MARCH)
        assertEquals(at("2027-03-05T03:30:00Z"), next(c, "2026-12-21T04:00:00Z"))
        assertEquals(at("2028-03-05T03:30:00Z"), next(c, "2027-03-05T04:00:00Z"))
    }

    @Test
    fun yearlyLaterInTheSameYear() {
        assertEquals(
            at("2026-12-28T03:30:00Z"),
            next(Cadence.Yearly(nine, 28, Month.DECEMBER), "2026-12-21T04:00:00Z"),
        )
    }

    @Test
    fun yearlyFebruary28IsAlwaysValid() {
        assertEquals(
            at("2027-02-28T03:30:00Z"),
            next(Cadence.Yearly(nine, 28, Month.FEBRUARY), "2026-12-21T04:00:00Z"),
        )
    }

    // London is UTC+0 until 2027-03-28 01:00Z, then UTC+1 (BST).

    @Test
    fun londonDailyBeforeSpringSwitchIsGmt() {
        assertEquals(
            at("2027-03-27T09:00:00Z"),
            next(Cadence.Daily(nine), "2027-03-26T12:00:00Z", london),
        )
    }

    @Test
    fun londonDailyAcrossSpringSwitchMovesToBst() {
        // 09:00 on the 28th is BST (UTC+1) = 08:00Z, not 09:00Z
        assertEquals(
            at("2027-03-28T08:00:00Z"),
            next(Cadence.Daily(nine), "2027-03-27T12:00:00Z", london),
        )
    }

    @Test
    fun londonDailyTimeInTheSpringGapShiftsForward() {
        // 01:30 does not exist on 2027-03-28; java.time moves it to 02:30 BST = 01:30Z
        assertEquals(
            at("2027-03-28T01:30:00Z"),
            next(Cadence.Daily(LocalTime.of(1, 30)), "2027-03-27T12:00:00Z", london),
        )
    }

    @Test
    fun londonHourlyAcrossSpringSwitch() {
        // 00:45 GMT, :30 passed -> next :30 is 01:30Z (02:30 BST)
        assertEquals(
            at("2027-03-28T01:30:00Z"),
            next(Cadence.Hourly(30), "2027-03-28T00:45:00Z", london),
        )
    }

    @Test
    fun londonWeeklyAcrossSpringSwitch() {
        // Sunday 2027-03-28 09:00 BST = 08:00Z
        assertEquals(
            at("2027-03-28T08:00:00Z"),
            next(Cadence.Weekly(nine, DayOfWeek.SUNDAY), "2027-03-24T12:00:00Z", london),
        )
    }

    @Test
    fun londonMonthlyAcrossSpringSwitch() {
        assertEquals(
            at("2027-04-05T08:00:00Z"),
            next(Cadence.Monthly(nine, 5), "2027-03-05T12:00:00Z", london),
        )
    }

    // Chatham's offset is +13:45 and then +12:45, so the repeated hour does not start on a whole one.
    @Test
    fun hourlyNeverGivesAPassedTimeInARepeatedQuarterHour() {
        assertEquals(
            at("2026-04-04T15:05:00Z"),
            next(Cadence.Hourly(50), "2026-04-04T14:14:18Z", java.time.ZoneId.of("Pacific/Chatham")),
        )
    }

    // Lord Howe moves by half an hour: 02:00 becomes 02:30 in spring, and minute 15 is next shown at 03:15.
    @Test
    fun hourlyWaitsForTheClockToShowItsMinuteAfterAHalfHourJump() {
        val lordHowe = java.time.ZoneId.of("Australia/Lord_Howe")
        val next = next(Cadence.Hourly(15), "2026-10-03T14:50:00Z", lordHowe)!!
        assertEquals(15, next.atZone(lordHowe).minute)
    }
}
