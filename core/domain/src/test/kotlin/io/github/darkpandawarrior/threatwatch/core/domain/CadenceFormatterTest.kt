package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class CadenceFormatterTest {
    private val nine = LocalTime.of(9, 0)

    private fun s(c: Cadence, zone: ZoneId = kolkata) = CadenceFormatter.summary(c, zone)

    @Test
    fun realtime() = assertEquals("Realtime, Asia/Kolkata", s(Cadence.Realtime))

    @Test
    fun hourly() {
        assertEquals("Hourly at :15, Asia/Kolkata", s(Cadence.Hourly(15)))
        assertEquals("Hourly at :00, Asia/Kolkata", s(Cadence.Hourly(0)))
        assertEquals("Hourly at :05, Asia/Kolkata", s(Cadence.Hourly(5)))
    }

    @Test
    fun daily() {
        assertEquals("Daily, 09:00, Asia/Kolkata", s(Cadence.Daily(nine)))
        assertEquals("Daily, 09:05, Asia/Kolkata", s(Cadence.Daily(LocalTime.of(9, 5))))
        assertEquals("Daily, 18:30, Asia/Kolkata", s(Cadence.Daily(LocalTime.of(18, 30))))
    }

    @Test
    fun weekly() {
        assertEquals("Weekly, Mondays 09:00, Asia/Kolkata", s(Cadence.Weekly(nine, DayOfWeek.MONDAY)))
        assertEquals("Weekly, Sundays 09:00, Asia/Kolkata", s(Cadence.Weekly(nine, DayOfWeek.SUNDAY)))
    }

    @Test
    fun monthly() {
        assertEquals("Monthly, on the 5th at 09:00, Asia/Kolkata", s(Cadence.Monthly(nine, 5)))
    }

    @Test
    fun yearly() {
        assertEquals(
            "Yearly, 5 March at 09:00, Asia/Kolkata",
            s(Cadence.Yearly(nine, 5, Month.MARCH)),
        )
    }

    @Test
    fun timezoneIsAlwaysLast() {
        assertEquals("Daily, 09:00, Europe/London", s(Cadence.Daily(nine), london))
        assertEquals("Realtime, UTC", s(Cadence.Realtime, ZoneId.of("UTC")))
    }

    @Test
    fun ordinals() {
        val expected =
            mapOf(
                1 to "1st", 2 to "2nd", 3 to "3rd", 4 to "4th", 10 to "10th",
                11 to "11th", 12 to "12th", 13 to "13th", 14 to "14th",
                20 to "20th", 21 to "21st", 22 to "22nd", 23 to "23rd", 24 to "24th", 28 to "28th",
            )
        for ((n, text) in expected) assertEquals(text, CadenceFormatter.ordinal(n), "n=$n")
    }

    @Test
    fun monthlyUsesOrdinals() {
        assertEquals("Monthly, on the 21st at 09:00, Asia/Kolkata", s(Cadence.Monthly(nine, 21)))
        assertEquals("Monthly, on the 12th at 09:00, Asia/Kolkata", s(Cadence.Monthly(nine, 12)))
    }

    @Test
    fun localeChangesDayAndMonthNames() {
        assertEquals(
            "Yearly, 5 mars at 09:00, Asia/Kolkata",
            CadenceFormatter.summary(Cadence.Yearly(nine, 5, Month.MARCH), kolkata, Locale.FRENCH),
        )
    }
}
