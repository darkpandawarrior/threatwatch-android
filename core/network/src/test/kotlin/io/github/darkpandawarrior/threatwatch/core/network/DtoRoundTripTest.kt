package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PushPayloadDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.RevokeDeviceResponse
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Each payload shape in the API document, re-typed with neutral values, decoded and re-encoded. */
class DtoRoundTripTest {
    private val json = ThreatWatchJson

    private val pageHead =
        """"count": 42, "page": 1, "size": 20, "total_pages": 3, "limit": 20, "offset": 0, "has_next": true, "has_previous": false"""

    @Test
    fun `sections and filter options`() {
        val sections = json.decodeFromString<SectionsDto>("""{"items":[{"key":"ransomware_activity","label":"Ransomware Activity"}]}""")
        assertEquals("ransomware_activity", sections.items.single().key)

        val options = json.decodeFromString<FilterOptionsDto>("""{"items":[{"value":"India","label":"India"}]}""")
        assertEquals("India", options.items.single().value)
    }

    @Test
    fun `feed cards page, including a page with is_expand and a card without optional fields`() {
        val page =
            json.decodeFromString<PageDto<StoryCardDto>>(
                """{$pageHead, "is_expand": false, "items": [
                  {"activity_key":"k:1","title":"Example headline","at_a_glance":"Short.","published_ts":"2026-10-23T13:32:00Z",
                   "section_label":"Incidents and Breaches","read_time_minutes":3},
                  {"activity_key":"k:2","title":"Bare card","published_ts":"2026-10-23T13:32:00Z","section_label":"X"}]}""",
            )
        assertEquals(42, page.count)
        assertEquals(3, page.totalPages)
        assertTrue(page.hasNext)
        assertFalse(page.hasPrevious)
        assertEquals(false, page.isExpand)
        assertEquals("Incidents and Breaches", page.items[0].sectionLabel)
        assertNull(page.items[1].atAGlance)
        assertNull(page.items[1].readTimeMinutes)
    }

    @Test
    fun `full story maps the vendor's observation key to a neutral property`() {
        val story =
            json.decodeFromString<StoryDto>(
                """{"activity_key":"k:1","title":"T","summary":"S","source":"rss_feed","source_url":"https://example.com/a",
                "tlp":"Clear","is_ransomware":true,"actor_names":["Actor A"],"section_label":"Incidents and Breaches",
                "malware":["Family 1"],"tools":["Tool X"],"techniques":["T1486"],"cves":["CVE-2026-0001"],
                "vendors":["Vendor"],"products":["Product"],"target_sectors":["Healthcare"],"target_countries":["India"],
                "published_ts":"2026-10-23T13:32:00Z","icounter_observation":"Observed edge exploitation.",
                "at_a_glance":"G","how_the_attack_works":"H","read_time_minutes":3,"a_field_added_later":1}""",
            )
        assertEquals("Observed edge exploitation.", story.analystObservation)
        assertEquals(listOf("T1486"), story.techniques)
        assertTrue(story.isRansomware)
        // Re-encoding keeps the wire name.
        assertTrue(json.encodeToString(story).contains("\"icounter_observation\""))
    }

    @Test
    fun `a sparse story decodes with defaults`() {
        val story = json.decodeFromString<StoryDto>("""{"activity_key":"k","title":"T","section_label":"S","published_ts":"2026-10-23T13:32:00Z"}""")
        assertEquals(emptyList(), story.cves)
        assertEquals(false, story.isRansomware)
        assertNull(story.analystObservation)
    }

    @Test
    fun `device register request, response and revoke`() {
        val request = json.encodeToString(RegisterDeviceRequest("android", "tok", "Test Pixel"))
        assertEquals("""{"platform":"android","fcm_token":"tok","device_label":"Test Pixel"}""", request)

        val device =
            json.decodeFromString<NotificationDeviceDto>(
                """{"id":"5b0e2c4e-3a8d-4a52-a9a4-0b9e6f0d1c11","platform":"android","device_label":"Test Pixel",
                "created_at":"2026-10-23T12:20:00Z","updated_at":"2026-10-23T12:20:00Z","last_seen_at":"2026-10-23T12:20:00Z","revoked_at":null}""",
            )
        assertNull(device.revokedAt)
        assertEquals("revoked", json.decodeFromString<RevokeDeviceResponse>("""{"status":"revoked"}""").status)
    }

    @Test
    fun `subscription page with an hourly and a realtime item`() {
        val page =
            json.decodeFromString<PageDto<SubscriptionDto>>(
                """{"count":2,"page":1,"size":20,"total_pages":1,"limit":20,"offset":0,"has_next":false,"has_previous":false,"items":[
                {"id":"a","name":"All","categories":["incidents_and_breaches"],"actors":[],"ransomware_families":[],"products":[],"tools":[],
                 "techniques":[],"vendors":[],"target_sectors":[],"target_countries":[],"cadence":"hourly","cadence_minute":0,
                 "cadence_time":null,"cadence_day_of_week":null,"cadence_day_of_month":null,"cadence_month":null,"timezone":"Asia/Kolkata",
                 "next_fire_at":"2026-10-23T18:30:00Z","is_paused":false,"created_at":"2026-10-23T14:01:03.657923Z","updated_at":"2026-10-23T17:31:00.952931Z"},
                {"id":"b","name":"Incident alert","categories":["incidents_and_breaches"],"cadence":"realtime","timezone":"Asia/Kolkata",
                 "next_fire_at":"2026-10-23T17:04:16.518678Z","is_paused":true,"created_at":"2026-10-23T12:55:51.905842Z","updated_at":"2026-10-23T17:04:16.518678Z"}]}""",
            )
        assertEquals(0, page.items[0].cadenceMinute)
        assertEquals("hourly", page.items[0].cadence)
        assertNull(page.items[1].cadenceMinute)
        assertTrue(page.items[1].isPaused)
    }

    @Test
    fun `create request omits unset cadence fields and null filters`() {
        val body =
            json.encodeToString(
                CreateSubscriptionRequest(
                    name = "Healthcare ransomware",
                    categories = listOf("ransomware_activity"),
                    targetSectors = listOf("Healthcare"),
                    cadence = "weekly",
                    cadenceTime = "09:00:00",
                    cadenceDayOfWeek = 0,
                    timezone = "Asia/Kolkata",
                ),
            )
        val keys = json.parseToJsonElement(body).jsonObject.keys
        assertEquals(
            setOf("name", "categories", "target_sectors", "cadence", "cadence_time", "cadence_day_of_week", "timezone"),
            keys,
        )
    }

    @Test
    fun `window matches decode the window block and a numeric matched_count`() {
        val result =
            json.decodeFromString<WindowMatchesDto>(
                """{"count":1,"page":1,"size":20,"total_pages":1,"limit":20,"offset":0,"has_next":false,"has_previous":false,
                "window":{"id":"w","window_start_at":"2026-10-23T13:31:00Z","window_end_at":"2026-10-23T13:33:00Z","matched_count":1,
                "sent_at":"2026-10-23T17:23:56.633701Z"},
                "items":[{"activity_key":"k:1","title":"T","at_a_glance":"G","published_ts":"2026-10-23T13:32:00Z","section_label":"S","read_time_minutes":3}]}""",
            )
        assertEquals(1, result.window.matchedCount)
        assertEquals("k:1", result.items.single().activityKey)
    }

    @Test
    fun `push payload keeps matched_count as a string`() {
        val push =
            json.decodeFromString<PushPayloadDto>(
                """{"title":"Incident alert","body":"Headline and 2 more","data":{"window_id":"w","subscription_id":"s","matched_count":"3"}}""",
            )
        assertEquals("3", push.data.matchedCount)
        assertEquals("w", push.data.windowId)
    }

    @Test
    fun `a PATCH body is a plain JsonObject so an empty list survives`() {
        val patch = json.encodeToString(JsonObject.serializer(), json.parseToJsonElement("""{"target_countries":[]}""").jsonObject)
        assertEquals("""{"target_countries":[]}""", patch)
    }
}
