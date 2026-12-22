package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubscriptionWireTest {
    private fun dto(
        cadence: String = "realtime",
        minute: Int? = null,
        time: String? = null,
        dow: Int? = null,
        dom: Int? = null,
        month: Int? = null,
        timezone: String = "Asia/Kolkata",
    ) = SubscriptionDto(
        id = "s1",
        name = "Healthcare",
        categories = listOf("ransomware_activity"),
        actors = listOf("LockBit"),
        ransomwareFamilies = listOf("Akira"),
        targetSectors = listOf("Healthcare"),
        cadence = cadence,
        cadenceMinute = minute,
        cadenceTime = time,
        cadenceDayOfWeek = dow,
        cadenceDayOfMonth = dom,
        cadenceMonth = month,
        timezone = timezone,
        nextFireAt = "2026-10-26T03:30:00Z",
        isPaused = true,
        createdAt = "2026-10-23T12:25:58.581023Z",
        updatedAt = "2026-10-23T12:25:58+00:00",
    )

    // ---- dto -> model ----

    @Test
    fun `maps ids, names, filters, instants, zone and pause`() {
        val s = dto().toModel()
        assertEquals("s1", s.id)
        assertEquals(listOf("LockBit"), s.filters[FilterField.Actors])
        assertEquals(listOf("Akira"), s.filters[FilterField.RansomwareFamilies])
        assertEquals(emptyList(), s.filters[FilterField.Tools])
        assertFalse(FilterField.Tools in s.filters.values, "empty wire lists are not kept as keys")
        assertEquals(ZoneId.of("Asia/Kolkata"), s.timezone)
        assertEquals(Instant.parse("2026-10-26T03:30:00Z"), s.nextFireAt)
        assertEquals(Instant.parse("2026-10-23T12:25:58.581023Z"), s.createdAt)
        assertEquals(Instant.parse("2026-10-23T12:25:58Z"), s.updatedAt)
        assertTrue(s.isPaused)
    }

    @Test
    fun `every cadence kind decodes`() {
        assertEquals(Cadence.Realtime, dto().toModel().cadence)
        assertEquals(Cadence.Hourly(15), dto("hourly", minute = 15).toModel().cadence)
        assertEquals(Cadence.Daily(LocalTime.of(9, 0)), dto("daily", time = "09:00:00").toModel().cadence)
        assertEquals(
            Cadence.Weekly(LocalTime.of(9, 30), DayOfWeek.MONDAY),
            dto("weekly", time = "09:30:00", dow = 0).toModel().cadence,
        )
        assertEquals(
            Cadence.Weekly(LocalTime.of(18, 5, 7), DayOfWeek.SUNDAY),
            dto("weekly", time = "18:05:07", dow = 6).toModel().cadence,
        )
        assertEquals(Cadence.Monthly(LocalTime.NOON, 28), dto("monthly", time = "12:00:00", dom = 28).toModel().cadence)
        assertEquals(
            Cadence.Yearly(LocalTime.MIDNIGHT, 1, Month.MARCH),
            dto("yearly", time = "00:00:00", dom = 1, month = 3).toModel().cadence,
        )
    }

    @Test
    fun `wire day of week is monday zero`() {
        assertEquals(0, DayOfWeek.MONDAY.toWire())
        assertEquals(6, DayOfWeek.SUNDAY.toWire())
        DayOfWeek.entries.forEach { assertEquals(it, dayOfWeekFromWire(it.toWire())) }
    }

    @Test
    fun `a null next fire stays null`() {
        assertNull(dto().copy(nextFireAt = null).toModel().nextFireAt)
    }

    @Test
    fun `bad wire values are WireFormatException not a crash`() {
        assertFailsWith<WireFormatException> { dto("weekly", time = "09:00:00", dow = 7).toModel() }
        assertFailsWith<WireFormatException> { dto("weekly", time = "09:00:00").toModel() } // day missing
        assertFailsWith<WireFormatException> { dto("daily", time = "nine").toModel() }
        assertFailsWith<WireFormatException> { dto("daily").toModel() } // time missing
        assertFailsWith<WireFormatException> { dto("hourly", minute = 61).toModel() }
        assertFailsWith<WireFormatException> { dto("monthly", time = "09:00:00", dom = 31).toModel() }
        assertFailsWith<WireFormatException> { dto("yearly", time = "09:00:00", dom = 1, month = 13).toModel() }
        assertFailsWith<WireFormatException> { dto("fortnightly").toModel() }
        assertFailsWith<WireFormatException> { dto(timezone = "Mars/Olympus").toModel() }
        assertFailsWith<WireFormatException> { dto().copy(createdAt = "yesterday").toModel() }
    }

    // ---- draft -> create body ----

    private fun draft(
        kind: CadenceKind,
        minute: Int? = null,
        time: LocalTime? = null,
        dow: DayOfWeek? = null,
        dom: Int? = null,
        month: Month? = null,
    ) = SubscriptionDraft(
        name = "Healthcare",
        filters = SubscriptionFilters(mapOf(FilterField.TargetSectors to listOf("Healthcare"), FilterField.Tools to listOf("Cobalt Strike", "Mimikatz"))),
        cadenceKind = kind,
        minute = minute,
        time = time,
        dayOfWeek = dow,
        dayOfMonth = dom,
        month = month,
        timezone = ZoneId.of("Asia/Kolkata"),
    )

    @Test
    fun `create body carries only the filters that are set and the cadence fields its kind needs`() {
        val r = draft(CadenceKind.Weekly, time = LocalTime.of(9, 0), dow = DayOfWeek.MONDAY).toCreateRequest()!!
        assertEquals("Healthcare", r.name)
        assertEquals(listOf("Healthcare"), r.targetSectors)
        assertEquals(listOf("Cobalt Strike", "Mimikatz"), r.tools)
        assertNull(r.categories)
        assertNull(r.actors)
        assertEquals("weekly", r.cadence)
        assertEquals("09:00:00", r.cadenceTime)
        assertEquals(0, r.cadenceDayOfWeek)
        assertNull(r.cadenceMinute)
        assertNull(r.cadenceDayOfMonth)
        assertNull(r.cadenceMonth)
        assertEquals("Asia/Kolkata", r.timezone)
    }

    @Test
    fun `create body for every cadence kind`() {
        val t = LocalTime.of(7, 45)
        val rt = draft(CadenceKind.Realtime).toCreateRequest()!!
        assertEquals("realtime", rt.cadence)
        assertTrue(listOf(rt.cadenceMinute, rt.cadenceDayOfWeek, rt.cadenceDayOfMonth, rt.cadenceMonth).all { it == null } && rt.cadenceTime == null)
        val h = draft(CadenceKind.Hourly, minute = 15).toCreateRequest()!!
        assertEquals("hourly" to 15, h.cadence to h.cadenceMinute)
        assertNull(h.cadenceTime)
        val d = draft(CadenceKind.Daily, time = t).toCreateRequest()!!
        assertEquals("daily" to "07:45:00", d.cadence to d.cadenceTime)
        val m = draft(CadenceKind.Monthly, time = t, dom = 28).toCreateRequest()!!
        assertEquals(28, m.cadenceDayOfMonth)
        assertNull(m.cadenceMonth)
        val y = draft(CadenceKind.Yearly, time = t, dom = 3, month = Month.DECEMBER).toCreateRequest()!!
        assertEquals(listOf(3, 12), listOf(y.cadenceDayOfMonth, y.cadenceMonth))
    }

    @Test
    fun `an incomplete draft has no create body`() {
        assertNull(draft(CadenceKind.Weekly, time = LocalTime.NOON).toCreateRequest())
    }

    // ---- patch -> JsonObject ----

    @Test
    fun `an empty patch is an empty object`() {
        assertTrue(SubscriptionPatch().toJson().isEmpty())
    }

    @Test
    fun `only changed keys are sent`() {
        val body = SubscriptionPatch(name = "Renamed").toJson()
        assertEquals(setOf("name"), body.keys)
        assertEquals("Renamed", body.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun `filters are arrays and an empty list clears`() {
        val body =
            SubscriptionPatch(
                filters = mapOf(FilterField.TargetCountries to listOf("India"), FilterField.Actors to emptyList()),
            ).toJson()
        assertEquals(setOf("target_countries", "actors"), body.keys)
        assertEquals(JsonArray(listOf(JsonPrimitive("India"))), body["target_countries"])
        assertEquals(JsonArray(emptyList()), body["actors"])
    }

    @Test
    fun `is_paused never rides on the editor patch`() {
        assertTrue(SubscriptionPatch(isPaused = true).toJson().isEmpty())
        val body = SubscriptionPatch(name = "x", isPaused = false).toJson()
        assertFalse("is_paused" in body)
    }

    @Test
    fun `a timezone change sends only the timezone`() {
        val body = SubscriptionPatch(timezone = ZoneId.of("Europe/Paris")).toJson()
        assertEquals(setOf("timezone"), body.keys)
        assertEquals("Europe/Paris", body.getValue("timezone").jsonPrimitive.content)
    }

    private val cadenceKeys =
        setOf("cadence", "cadence_minute", "cadence_time", "cadence_day_of_week", "cadence_day_of_month", "cadence_month")

    @Test
    fun `every cadence kind sends all six cadence keys with explicit nulls for the unused ones`() {
        val t = LocalTime.of(6, 5)
        val cases =
            listOf(
                Cadence.Realtime to mapOf("cadence" to "realtime"),
                Cadence.Hourly(15) to mapOf("cadence" to "hourly", "cadence_minute" to 15),
                Cadence.Daily(t) to mapOf("cadence" to "daily", "cadence_time" to "06:05:00"),
                Cadence.Weekly(t, DayOfWeek.FRIDAY) to mapOf("cadence" to "weekly", "cadence_time" to "06:05:00", "cadence_day_of_week" to 4),
                Cadence.Monthly(t, 28) to mapOf("cadence" to "monthly", "cadence_time" to "06:05:00", "cadence_day_of_month" to 28),
                Cadence.Yearly(t, 1, Month.JANUARY) to
                    mapOf("cadence" to "yearly", "cadence_time" to "06:05:00", "cadence_day_of_month" to 1, "cadence_month" to 1),
            )
        for ((cadence, expected) in cases) {
            val body = SubscriptionPatch(cadence = cadence).toJson()
            assertEquals(cadenceKeys, body.keys, "kind ${cadence.kind}")
            for (key in cadenceKeys) {
                when (val want = expected[key]) {
                    null -> assertEquals(JsonNull, body[key], "$key must be explicit null for ${cadence.kind}")
                    is Int -> assertEquals(want, body.getValue(key).jsonPrimitive.int, "$key for ${cadence.kind}")
                    else -> assertEquals(want, body.getValue(key).jsonPrimitive.content, "$key for ${cadence.kind}")
                }
            }
        }
    }

    @Test
    fun `cadence and timezone change together`() {
        val body = SubscriptionPatch(cadence = Cadence.Hourly(15), timezone = ZoneId.of("Asia/Kolkata")).toJson()
        assertEquals(cadenceKeys + "timezone", body.keys)
    }

    @Test
    fun `pause body is just is_paused`() {
        assertEquals(setOf("is_paused"), pauseBody(true).keys)
        assertEquals("true", pauseBody(true).getValue("is_paused").jsonPrimitive.content)
        assertEquals("false", pauseBody(false).getValue("is_paused").jsonPrimitive.content)
    }
}
