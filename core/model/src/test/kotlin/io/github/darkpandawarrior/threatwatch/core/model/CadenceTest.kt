package io.github.darkpandawarrior.threatwatch.core.model

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CadenceTest {
    private val nine = LocalTime.of(9, 0)

    @Test
    fun hourlyAcceptsEveryMinuteInRange() {
        assertEquals(0, Cadence.Hourly(0).minute)
        assertEquals(59, Cadence.Hourly(59).minute)
    }

    @Test
    fun hourlyRejectsMinuteOutsideRange() {
        assertFailsWith<IllegalArgumentException> { Cadence.Hourly(-1) }
        assertFailsWith<IllegalArgumentException> { Cadence.Hourly(60) }
    }

    @Test
    fun monthlyAcceptsDay1To28() {
        assertEquals(1, Cadence.Monthly(nine, 1).dayOfMonth)
        assertEquals(28, Cadence.Monthly(nine, 28).dayOfMonth)
    }

    @Test
    fun monthlyRejectsDayOutsideRange() {
        assertFailsWith<IllegalArgumentException> { Cadence.Monthly(nine, 0) }
        assertFailsWith<IllegalArgumentException> { Cadence.Monthly(nine, 29) }
    }

    @Test
    fun yearlyAcceptsDay1To28AndRejectsOthers() {
        assertEquals(28, Cadence.Yearly(nine, 28, Month.FEBRUARY).dayOfMonth)
        assertFailsWith<IllegalArgumentException> { Cadence.Yearly(nine, 0, Month.MARCH) }
        assertFailsWith<IllegalArgumentException> { Cadence.Yearly(nine, 31, Month.MARCH) }
    }

    @Test
    fun kindMatchesVariant() {
        assertEquals(CadenceKind.Realtime, Cadence.Realtime.kind)
        assertEquals(CadenceKind.Hourly, Cadence.Hourly(5).kind)
        assertEquals(CadenceKind.Daily, Cadence.Daily(nine).kind)
        assertEquals(CadenceKind.Weekly, Cadence.Weekly(nine, DayOfWeek.MONDAY).kind)
        assertEquals(CadenceKind.Monthly, Cadence.Monthly(nine, 5).kind)
        assertEquals(CadenceKind.Yearly, Cadence.Yearly(nine, 5, Month.MARCH).kind)
    }
}
