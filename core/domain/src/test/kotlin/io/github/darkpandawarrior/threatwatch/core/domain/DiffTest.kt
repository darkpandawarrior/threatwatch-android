package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiffTest {
    private val nine = LocalTime.of(9, 0)
    private val original =
        subscription(
            cadence = Cadence.Weekly(nine, DayOfWeek.MONDAY),
            filters =
                filtersOf(
                    FilterField.Categories to listOf("incidents_and_breaches", "ransomware_activity"),
                    FilterField.TargetCountries to listOf("India"),
                ),
        )

    private fun patch(draft: SubscriptionDraft): SubscriptionPatch {
        val result = diff(original, draft)
        assertIs<Outcome.Success<SubscriptionPatch>>(result)
        return result.value
    }

    private val unchanged = SubscriptionDraft.from(original)

    @Test
    fun noChangeIsEmptyPatch() {
        val p = patch(unchanged)
        assertTrue(p.isEmpty)
        assertEquals(SubscriptionPatch(), p)
    }

    @Test
    fun reorderedFilterValuesAreNotAChange() {
        val d =
            unchanged.copy(
                filters =
                    unchanged.filters.with(
                        FilterField.Categories,
                        listOf("ransomware_activity", "incidents_and_breaches"),
                    ),
            )
        assertTrue(patch(d).isEmpty)
    }

    @Test
    fun nameOnly() {
        val p = patch(unchanged.copy(name = "Renamed"))
        assertEquals(SubscriptionPatch(name = "Renamed"), p)
    }

    @Test
    fun oneFilterChangedSendsOnlyThatField() {
        val d = unchanged.copy(filters = unchanged.filters.with(FilterField.TargetCountries, listOf("India", "Japan")))
        val p = patch(d)
        assertEquals(mapOf(FilterField.TargetCountries to listOf("India", "Japan")), p.filters)
        assertNull(p.name)
        assertNull(p.cadence)
    }

    @Test
    fun newFilterFieldIsSent() {
        val d = unchanged.copy(filters = unchanged.filters.with(FilterField.Vendors, listOf("Fortinet")))
        assertEquals(mapOf(FilterField.Vendors to listOf("Fortinet")), patch(d).filters)
    }

    @Test
    fun clearedFilterIsSentAsEmptyList() {
        val d = unchanged.copy(filters = unchanged.filters.with(FilterField.TargetCountries, emptyList()))
        assertEquals(mapOf(FilterField.TargetCountries to emptyList<String>()), patch(d).filters)
    }

    @Test
    fun clearingTheLastFilterIsAValidationError() {
        val only = subscription(filters = filtersOf(FilterField.Actors to listOf("LockBit")), cadence = Cadence.Realtime)
        val d = SubscriptionDraft.from(only).copy(filters = filtersOf())
        val result = diff(only, d)
        assertIs<Outcome.Failure>(result)
        val error = assertIs<DataError.Validation>(result.error)
        assertEquals("filters", error.field)
    }

    @Test
    fun invalidDraftNeverProducesAPatch() {
        assertIs<Outcome.Failure>(diff(original, unchanged.copy(name = " ")))
        assertIs<Outcome.Failure>(diff(original, unchanged.copy(time = null)))
    }

    @Test
    fun cadenceFieldChangeSendsWholeGroup() {
        val p = patch(unchanged.copy(dayOfWeek = DayOfWeek.FRIDAY))
        assertEquals(Cadence.Weekly(nine, DayOfWeek.FRIDAY), p.cadence)
        assertTrue(p.filters.isEmpty())
    }

    @Test
    fun cadenceTimeChangeSendsWholeGroup() {
        val p = patch(unchanged.copy(time = LocalTime.of(18, 30)))
        assertEquals(Cadence.Weekly(LocalTime.of(18, 30), DayOfWeek.MONDAY), p.cadence)
    }

    @Test
    fun kindChangeSendsNewCadence() {
        val p = patch(unchanged.withKind(CadenceKind.Daily))
        assertEquals(Cadence.Daily(nine), p.cadence)
    }

    @Test
    fun kindChangeToRealtime() {
        assertEquals(Cadence.Realtime, patch(unchanged.withKind(CadenceKind.Realtime)).cadence)
    }

    @Test
    fun timezoneOnly() {
        val utc = ZoneId.of("UTC")
        val p = patch(unchanged.copy(timezone = utc))
        assertEquals(SubscriptionPatch(timezone = utc), p)
    }

    @Test
    fun pauseOnly() {
        assertEquals(SubscriptionPatch(isPaused = true), patch(unchanged.copy(isPaused = true)))
    }

    @Test
    fun resumeOnly() {
        val pausedOriginal = original.copy(isPaused = true)
        val result = diff(pausedOriginal, SubscriptionDraft.from(pausedOriginal).copy(isPaused = false))
        assertEquals(SubscriptionPatch(isPaused = false), (result as Outcome.Success).value)
    }

    @Test
    fun combinedChangesAreAllPresent() {
        val d = unchanged.copy(name = "N", isPaused = true, timezone = ZoneId.of("UTC"))
        val p = patch(d)
        assertEquals("N", p.name)
        assertEquals(true, p.isPaused)
        assertEquals(ZoneId.of("UTC"), p.timezone)
    }
}
