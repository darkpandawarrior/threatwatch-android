package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubscriptionDraftTest {
    private val nine = LocalTime.of(9, 0)
    private val base =
        SubscriptionDraft(
            name = "Alert",
            filters = filtersOf(FilterField.Actors to listOf("LockBit")),
            timezone = kolkata,
        )

    @Test
    fun validRealtimeHasNoErrors() {
        assertEquals(emptyList(), base.validate())
        assertEquals(Cadence.Realtime, base.toCadence())
    }

    @Test
    fun blankNameIsAnError() {
        assertEquals(listOf(DraftError.NameBlank), base.copy(name = "   ").validate())
    }

    @Test
    fun noFilterIsAnError() {
        assertEquals(listOf(DraftError.NoFilter), base.copy(filters = filtersOf()).validate())
        assertEquals(
            listOf(DraftError.NoFilter),
            base.copy(filters = filtersOf(FilterField.Actors to emptyList())).validate(),
        )
    }

    @Test
    fun nameAndFilterErrorsAreReportedTogether() {
        assertEquals(
            listOf(DraftError.NameBlank, DraftError.NoFilter),
            base.copy(name = "", filters = filtersOf()).validate(),
        )
    }

    @Test
    fun hourlyNeedsMinuteInRange() {
        val d = base.copy(cadenceKind = CadenceKind.Hourly)
        assertEquals(listOf(DraftError.MissingCadenceField(CadenceField.Minute)), d.validate())
        assertNull(d.toCadence())
        assertEquals(listOf(DraftError.CadenceFieldOutOfRange(CadenceField.Minute)), d.copy(minute = 60).validate())
        assertEquals(listOf(DraftError.CadenceFieldOutOfRange(CadenceField.Minute)), d.copy(minute = -1).validate())
        assertNull(d.copy(minute = 60).toCadence())
        assertEquals(Cadence.Hourly(0), d.copy(minute = 0).toCadence())
        assertEquals(Cadence.Hourly(59), d.copy(minute = 59).toCadence())
    }

    @Test
    fun dailyNeedsTime() {
        val d = base.copy(cadenceKind = CadenceKind.Daily)
        assertEquals(listOf(DraftError.MissingCadenceField(CadenceField.Time)), d.validate())
        assertNull(d.toCadence())
        assertEquals(Cadence.Daily(nine), d.copy(time = nine).toCadence())
    }

    @Test
    fun weeklyNeedsTimeAndDay() {
        val d = base.copy(cadenceKind = CadenceKind.Weekly)
        assertEquals(
            listOf(
                DraftError.MissingCadenceField(CadenceField.Time),
                DraftError.MissingCadenceField(CadenceField.DayOfWeek),
            ),
            d.validate(),
        )
        assertEquals(
            listOf(DraftError.MissingCadenceField(CadenceField.DayOfWeek)),
            d.copy(time = nine).validate(),
        )
        assertEquals(
            Cadence.Weekly(nine, DayOfWeek.MONDAY),
            d.copy(time = nine, dayOfWeek = DayOfWeek.MONDAY).toCadence(),
        )
    }

    @Test
    fun monthlyNeedsTimeAndDayInRange() {
        val d = base.copy(cadenceKind = CadenceKind.Monthly, time = nine)
        assertEquals(listOf(DraftError.MissingCadenceField(CadenceField.DayOfMonth)), d.validate())
        assertEquals(listOf(DraftError.CadenceFieldOutOfRange(CadenceField.DayOfMonth)), d.copy(dayOfMonth = 0).validate())
        assertEquals(listOf(DraftError.CadenceFieldOutOfRange(CadenceField.DayOfMonth)), d.copy(dayOfMonth = 29).validate())
        assertNull(d.copy(dayOfMonth = 29).toCadence())
        assertEquals(Cadence.Monthly(nine, 1), d.copy(dayOfMonth = 1).toCadence())
        assertEquals(Cadence.Monthly(nine, 28), d.copy(dayOfMonth = 28).toCadence())
    }

    @Test
    fun yearlyNeedsTimeDayAndMonth() {
        val d = base.copy(cadenceKind = CadenceKind.Yearly)
        assertEquals(
            listOf(
                DraftError.MissingCadenceField(CadenceField.Time),
                DraftError.MissingCadenceField(CadenceField.DayOfMonth),
                DraftError.MissingCadenceField(CadenceField.Month),
            ),
            d.validate(),
        )
        assertEquals(
            listOf(DraftError.CadenceFieldOutOfRange(CadenceField.DayOfMonth)),
            d.copy(time = nine, dayOfMonth = 31, month = Month.MARCH).validate(),
        )
        assertEquals(
            Cadence.Yearly(nine, 5, Month.MARCH),
            d.copy(time = nine, dayOfMonth = 5, month = Month.MARCH).toCadence(),
        )
    }

    @Test
    fun staleFieldsOfOtherKindsAreIgnored() {
        val d = base.copy(cadenceKind = CadenceKind.Daily, time = nine, minute = 99, dayOfMonth = 40)
        assertEquals(emptyList(), d.validate())
        assertEquals(Cadence.Daily(nine), d.toCadence())
    }

    @Test
    fun switchingBetweenTimeKindsCarriesTimeOver() {
        val weekly = base.copy(cadenceKind = CadenceKind.Weekly, time = nine, dayOfWeek = DayOfWeek.FRIDAY)
        val daily = weekly.withKind(CadenceKind.Daily)
        assertEquals(nine, daily.time)
        assertNull(daily.dayOfWeek)
        assertEquals(Cadence.Daily(nine), daily.toCadence())
        assertEquals(nine, daily.withKind(CadenceKind.Monthly).time)
        assertEquals(nine, daily.withKind(CadenceKind.Yearly).time)
    }

    @Test
    fun switchingMonthlyToYearlyKeepsDayOfMonth() {
        val monthly = base.copy(cadenceKind = CadenceKind.Monthly, time = nine, dayOfMonth = 5)
        val yearly = monthly.withKind(CadenceKind.Yearly)
        assertEquals(5, yearly.dayOfMonth)
        assertEquals(nine, yearly.time)
        assertNull(yearly.month)
        assertEquals(listOf(DraftError.MissingCadenceField(CadenceField.Month)), yearly.validate())
    }

    @Test
    fun switchingToHourlyOrRealtimeDropsEverythingElse() {
        val yearly = base.copy(
            cadenceKind = CadenceKind.Yearly, time = nine, dayOfMonth = 5, month = Month.MARCH,
            dayOfWeek = DayOfWeek.MONDAY,
        )
        val hourly = yearly.withKind(CadenceKind.Hourly)
        assertNull(hourly.time)
        assertNull(hourly.dayOfMonth)
        assertNull(hourly.month)
        assertNull(hourly.dayOfWeek)
        val realtime = yearly.withKind(CadenceKind.Realtime)
        assertNull(realtime.time)
        assertEquals(Cadence.Realtime, realtime.toCadence())
    }

    @Test
    fun switchingFromHourlyDropsMinute() {
        val hourly = base.copy(cadenceKind = CadenceKind.Hourly, minute = 15)
        assertNull(hourly.withKind(CadenceKind.Daily).minute)
        assertEquals(15, hourly.withKind(CadenceKind.Hourly).minute)
    }

    @Test
    fun fromSubscriptionRoundTripsEveryKind() {
        val cadences =
            listOf(
                Cadence.Realtime,
                Cadence.Hourly(15),
                Cadence.Daily(nine),
                Cadence.Weekly(nine, DayOfWeek.SUNDAY),
                Cadence.Monthly(nine, 28),
                Cadence.Yearly(nine, 5, Month.MARCH),
            )
        for (c in cadences) {
            val sub = subscription(cadence = c, isPaused = true)
            val draft = SubscriptionDraft.from(sub)
            assertEquals(c, draft.toCadence(), "cadence $c")
            assertEquals(emptyList(), draft.validate())
            assertEquals(sub.name, draft.name)
            assertEquals(sub.filters, draft.filters)
            assertEquals(sub.timezone, draft.timezone)
            assertTrue(draft.isPaused)
        }
    }
}
