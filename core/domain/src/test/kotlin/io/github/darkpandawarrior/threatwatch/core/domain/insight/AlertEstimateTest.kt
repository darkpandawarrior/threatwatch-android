package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertEstimateTest {
    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val nine = LocalTime.of(9, 0)

    private fun instants(vararg values: String) = values.map(Instant::parse)

    @Test
    fun `a daily draft replays the last seven checks in its own zone`() {
        val plan = planEstimate(Cadence.Daily(nine), kolkata, now)

        assertEquals((15..22).map { Instant.parse("2026-12-${it}T03:30:00Z") }, plan.boundaries)
        assertEquals(Instant.parse("2026-12-15T03:30:00Z"), plan.from)
        assertEquals(Instant.parse("2026-12-22T03:30:00Z"), plan.to)
    }

    @Test
    fun `stories are grouped by check, and one on the last check waits for the next`() {
        val boundaries = planEstimate(Cadence.Daily(nine), kolkata, now).boundaries!!
        val published =
            instants("2026-12-15T03:30:00Z", "2026-12-16T03:29:59Z", "2026-12-16T03:30:00Z", "2026-12-22T03:30:00Z")

        assertEquals(AlertEstimate(stories = 3, alerts = 2, largest = 2), estimateAlerts(boundaries, published))
    }

    @Test
    fun `a story with an unreadable time counts but sends nothing`() {
        val boundaries = planEstimate(Cadence.Daily(nine), kolkata, now).boundaries!!
        assertEquals(AlertEstimate(stories = 1, alerts = 0, largest = 0), estimateAlerts(boundaries, listOf(Instant.EPOCH)))
        assertEquals(AlertEstimate(stories = 0, alerts = 0, largest = 0), estimateAlerts(boundaries, emptyList()))
    }

    @Test
    fun `a weekly check keeps its wall clock across a clock change`() {
        val plan =
            planEstimate(Cadence.Weekly(nine, DayOfWeek.MONDAY), ZoneId.of("Europe/London"), Instant.parse("2026-10-27T12:00:00Z"))

        assertEquals(
            instants(
                "2026-09-28T08:00:00Z",
                "2026-10-05T08:00:00Z",
                "2026-10-12T08:00:00Z",
                "2026-10-19T08:00:00Z",
                "2026-10-26T09:00:00Z",
            ),
            plan.boundaries,
        )
    }

    @Test
    fun `an hourly draft replays a week of checks, the one due now included`() {
        val plan = planEstimate(Cadence.Hourly(0), ZoneId.of("UTC"), now)

        assertEquals(169, plan.boundaries!!.size)
        assertEquals(now.minus(Duration.ofHours(168)), plan.from)
        assertEquals(now, plan.to)
    }

    @Test
    fun `realtime and incomplete drafts look back a week, monthly and yearly thirty days`() {
        listOf(
            Cadence.Realtime to 7L,
            null to 7L,
            Cadence.Monthly(nine, 1) to 30L,
            Cadence.Yearly(nine, 1, Month.JANUARY) to 30L,
        ).forEach { (cadence, days) ->
            val plan = planEstimate(cadence, kolkata, now)
            assertEquals(EstimatePlan(now.minus(Duration.ofDays(days)), now, null), plan)
            assertNull(plan.boundaries)
        }
    }
}
