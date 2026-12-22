package io.github.darkpandawarrior.threatwatch.core.networkfake

import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class FakeSubscriptionsTest {
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness() }

    @After fun tearDown() = h.close()

    private fun create(extra: String, name: String = "T") =
        h.post("news-subscriptions", """{"name":"$name","categories":["incidents_and_breaches"],"timezone":"Asia/Kolkata",$extra}""")

    @Test
    fun `seeded subscriptions are listed newest first with the documented ids`() {
        val r = h.get("news-subscriptions")
        assertEquals(listOf("Healthcare ransomware", "All", "Incident alert"), r.items.map { it.s("name") })
        assertEquals(FakeSeed.SUBSCRIPTION_ID, r.items[2].s("id"))
        assertEquals("3", r.str("count"))
        assertEquals("true", r.items[0].jsonObject.getValue("is_paused").toString())
        assertEquals(7, r.items[1].jsonObject.getValue("categories").jsonArray.size)
        val paged = h.get("news-subscriptions", "limit" to "2", "offset" to "2")
        assertEquals(1, paged.items.size)
        assertEquals("false", paged.str("has_next"))
    }

    @Test
    fun `create returns 201 with next_fire_at computed in the subscription's timezone`() {
        // Clock: Monday 2026-12-21 10:00Z = 15:30 in Asia/Kolkata.
        val weekly = create(""""cadence":"weekly","cadence_time":"09:00:00","cadence_day_of_week":0""")
        assertEquals(201, weekly.code)
        assertEquals("2026-12-28T03:30:00Z", weekly.str("next_fire_at"), "Monday 09:00 IST already passed today")
        assertEquals("false", weekly.str("is_paused"))
        assertEquals("[]", weekly.json.getValue("actors").toString())

        assertEquals("2026-12-21T10:45:00Z", create(""""cadence":"hourly","cadence_minute":15""").str("next_fire_at"))
        assertEquals("2026-12-22T03:30:00Z", create(""""cadence":"daily","cadence_time":"09:00""" + "\"").str("next_fire_at"))
        assertEquals("2027-01-05T03:30:00Z", create(""""cadence":"monthly","cadence_time":"09:00:00","cadence_day_of_month":5""").str("next_fire_at"))
        assertEquals("2027-03-01T03:30:00Z", create(""""cadence":"yearly","cadence_time":"09:00:00","cadence_day_of_month":1,"cadence_month":3""").str("next_fire_at"))
        assertEquals("2026-12-21T10:00:00Z", create(""""cadence":"realtime"""").str("next_fire_at"))
    }

    @Test
    fun `cadence table matrix, every required field and every must-be-unset field`() {
        val fields = mapOf(
            "cadence_minute" to "5", "cadence_time" to "\"09:00:00\"", "cadence_day_of_week" to "1",
            "cadence_day_of_month" to "3", "cadence_month" to "2",
        )
        val required = mapOf(
            "realtime" to emptySet(),
            "hourly" to setOf("cadence_minute"),
            "daily" to setOf("cadence_time"),
            "weekly" to setOf("cadence_time", "cadence_day_of_week"),
            "monthly" to setOf("cadence_time", "cadence_day_of_month"),
            "yearly" to setOf("cadence_time", "cadence_day_of_month", "cadence_month"),
        )
        for ((cadence, req) in required) {
            fun body(fieldNames: Set<String>) = """"cadence":"$cadence"""" + fieldNames.joinToString("") { ",\"$it\":${fields.getValue(it)}" }
            assertEquals(201, create(body(req)).code, "$cadence with exactly its fields")
            for (missing in req) {
                val r = create(body(req - missing))
                assertEquals(422, r.code, "$cadence missing $missing")
                assertEquals(missing, r.str("field"))
            }
            for (extra in fields.keys - req) {
                val r = create(body(req + extra))
                assertEquals(422, r.code, "$cadence with extra $extra")
                assertEquals(extra, r.str("field"))
            }
        }
    }

    @Test
    fun `create validation of name, filters, cadence, ranges, timezone and body`() {
        fun field(r: Resp, code: Int = 422) = r.also { assertEquals(code, it.code, it.text) }.str("field")
        assertEquals("name", field(h.post("news-subscriptions", """{"categories":["x"],"cadence":"realtime"}""")))
        assertEquals("name", field(h.post("news-subscriptions", """{"name":"  ","categories":["x"],"cadence":"realtime"}""")))
        assertEquals("filters", field(h.post("news-subscriptions", """{"name":"n","cadence":"realtime"}""")))
        assertEquals("filters", field(h.post("news-subscriptions", """{"name":"n","actors":[],"cadence":"realtime"}""")))
        assertEquals("cadence", field(h.post("news-subscriptions", """{"name":"n","actors":["a"]}""")))
        assertEquals("cadence", field(h.post("news-subscriptions", """{"name":"n","actors":["a"],"cadence":"fortnightly"}""")))
        assertEquals("cadence_minute", field(create(""""cadence":"hourly","cadence_minute":60""")))
        assertEquals("cadence_day_of_week", field(create(""""cadence":"weekly","cadence_time":"09:00","cadence_day_of_week":7""")))
        assertEquals("cadence_day_of_month", field(create(""""cadence":"monthly","cadence_time":"09:00","cadence_day_of_month":29""")))
        assertEquals("cadence_month", field(create(""""cadence":"yearly","cadence_time":"09:00","cadence_day_of_month":1,"cadence_month":13""")))
        assertEquals("cadence_time", field(create(""""cadence":"daily","cadence_time":"9 o'clock"""" + "")))
        assertEquals("timezone", field(h.post("news-subscriptions", """{"name":"n","actors":["a"],"cadence":"realtime","timezone":"Mars/Olympus"}""")))
        assertEquals("actors", field(h.post("news-subscriptions", """{"name":"n","actors":"LockBit","cadence":"realtime"}""")))
        assertEquals(400, h.post("news-subscriptions", "{not json").code)
        assertEquals(400, h.post("news-subscriptions", "[]").code)
    }

    @Test
    fun `timezone defaults to UTC and a created subscription is listed first`() {
        val r = h.post("news-subscriptions", """{"name":"UTC one","actors":["LockBit"],"cadence":"daily","cadence_time":"09:00:00"}""")
        assertEquals("UTC", r.str("timezone"))
        assertEquals("2026-12-22T09:00:00Z", r.str("next_fire_at"))
        assertEquals("UTC one", h.get("news-subscriptions").items.first().s("name"))
    }

    @Test
    fun `patch changes only the keys sent`() {
        val id = FakeSeed.SUBSCRIPTION_ID
        val before = h.get("news-subscriptions").items.first { it.s("id") == id }.toString()
        h.clock.advanceSeconds(60)
        val r = h.patch("news-subscriptions/$id", """{"name":"Incident alert (India)","target_countries":["India"]}""")
        assertEquals(200, r.code)
        assertEquals("Incident alert (India)", r.str("name"))
        assertEquals("""["India"]""", r.json.getValue("target_countries").toString())
        assertEquals("""["incidents_and_breaches"]""", r.json.getValue("categories").toString(), "untouched filter kept")
        assertEquals("realtime", r.str("cadence"))
        assertTrue(r.str("updated_at")!! > before.substringAfter("\"updated_at\":\"").substringBefore("\""))
    }

    @Test
    fun `patch with an empty list clears a filter but the last filter cannot be cleared`() {
        val id = FakeSeed.HEALTHCARE_SUBSCRIPTION_ID
        val cleared = h.patch("news-subscriptions/$id", """{"target_sectors":[]}""")
        assertEquals(200, cleared.code)
        assertEquals("[]", cleared.json.getValue("target_sectors").toString())

        val sole = FakeSeed.SUBSCRIPTION_ID
        val r = h.patch("news-subscriptions/$sole", """{"categories":[]}""")
        assertEquals(422, r.code)
        assertEquals("filters", r.str("field"))
        // Not applied.
        assertEquals("""["incidents_and_breaches"]""", h.patch("news-subscriptions/$sole", """{}""").json.getValue("categories").toString())
    }

    @Test
    fun `patch cadence must come with its fields, and recomputes next_fire_at`() {
        val id = FakeSeed.SUBSCRIPTION_ID
        assertEquals("cadence", h.patch("news-subscriptions/$id", """{"cadence_minute":15}""").str("field"))
        assertEquals("cadence_minute", h.patch("news-subscriptions/$id", """{"cadence":"hourly"}""").str("field"))
        val r = h.patch("news-subscriptions/$id", """{"cadence":"hourly","cadence_minute":15,"timezone":"Asia/Kolkata"}""")
        assertEquals(200, r.code)
        assertEquals("hourly", r.str("cadence"))
        assertEquals("15", r.str("cadence_minute"))
        assertEquals("2026-12-21T10:45:00Z", r.str("next_fire_at"))
        // Changing the timezone alone moves a local-time cadence.
        val tz = h.patch("news-subscriptions/$id", """{"timezone":"UTC"}""")
        assertEquals("2026-12-21T10:15:00Z", tz.str("next_fire_at"))
        assertEquals("timezone", h.patch("news-subscriptions/$id", """{"timezone":"nowhere"}""").str("field"))
    }

    @Test
    fun `pause keeps next_fire_at, resume recomputes it`() {
        val id = FakeSeed.HEALTHCARE_SUBSCRIPTION_ID
        val paused = h.get("news-subscriptions").items.first { it.s("id") == id }
        assertEquals("true", paused.jsonObject.getValue("is_paused").toString())
        val seededFire = paused.s("next_fire_at")

        h.clock.advanceSeconds(10 * 24 * 3600L) // the seeded fire time is now in the past
        h.refreshToken() // and the 120 s token expired long ago
        val rename = h.patch("news-subscriptions/$id", """{"name":"Healthcare ransomware v2"}""")
        assertEquals(seededFire, rename.str("next_fire_at"), "an unrelated patch does not recompute")

        val resumed = h.patch("news-subscriptions/$id", """{"is_paused":false}""")
        assertEquals("false", resumed.str("is_paused"))
        assertTrue(resumed.str("next_fire_at")!! > seededFire, "resume recomputed from the new now")

        val pausedAgain = h.patch("news-subscriptions/$id", """{"is_paused":true}""")
        assertEquals("true", pausedAgain.str("is_paused"))
        assertEquals(resumed.str("next_fire_at"), pausedAgain.str("next_fire_at"))
    }

    @Test
    fun `soft delete returns 204, then the subscription is gone everywhere`() {
        val id = FakeSeed.ALL_SUBSCRIPTION_ID
        val deleted = h.delete("news-subscriptions/$id")
        assertEquals(204, deleted.code)
        assertEquals("", deleted.text)
        assertEquals(listOf("Healthcare ransomware", "Incident alert"), h.get("news-subscriptions").items.map { it.s("name") })
        assertEquals(404, h.delete("news-subscriptions/$id").code)
        assertEquals(404, h.patch("news-subscriptions/$id", """{"name":"x"}""").code)
        assertEquals(404, h.get("news-subscriptions/$id/matches").code)
        assertEquals(404, h.get("news-subscriptions/unknown/matches").code)
    }

    @Test
    fun `matches is a live filter, with fields mapped like the feed`() {
        val incidents = h.store.stories.count { it.sectionKey == "incidents_and_breaches" }
        val m = h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/matches", "limit" to "50")
        assertEquals(incidents, m.str("count")!!.toInt())
        assertEquals(null, m.str("is_expand"))
        assertTrue(m.items.all { it.s("section_label") == "Incidents and Breaches" })

        val byActor = h.post("news-subscriptions", """{"name":"LockBit","actors":["lockbit"],"cadence":"realtime"}""")
        val actorMatches = h.get("news-subscriptions/${byActor.str("id")}/matches", "limit" to "50")
        assertEquals(h.store.stories.count { s -> s.actorNames.any { it.equals("LockBit", true) } }, actorMatches.str("count")!!.toInt())

        val family = h.post("news-subscriptions", """{"name":"fam","ransomware_families":["LockBit 3.0"],"cadence":"realtime"}""")
        assertEquals(h.store.stories.count { "LockBit 3.0" in it.malware }, h.get("news-subscriptions/${family.str("id")}/matches", "limit" to "50").str("count")!!.toInt())

        val cat = h.post("news-subscriptions", """{"name":"and","categories":["ransomware_activity"],"target_sectors":["Healthcare"],"cadence":"realtime"}""")
        assertEquals(
            h.store.stories.count { it.sectionKey == "ransomware_activity" && "Healthcare" in it.targetSectors },
            h.get("news-subscriptions/${cat.str("id")}/matches", "limit" to "50").str("count")!!.toInt(),
        )
    }

    @Test
    fun `one matched story, and 404 for a story that does not match`() {
        val id = FakeSeed.SUBSCRIPTION_ID
        val matching = h.store.stories.first { it.sectionKey == "incidents_and_breaches" }
        assertEquals(matching.title, h.get("news-subscriptions/$id/matches/${matching.key}").str("title"))
        assertEquals(null, h.get("news-subscriptions/$id/matches/${matching.key}", "is_expand" to "false").str("summary"))
        val other = h.store.stories.first { it.sectionKey == "ransomware_activity" }
        assertEquals(404, h.get("news-subscriptions/$id/matches/${other.key}").code)
    }

    @Test
    fun `the seeded push reads as the API documents it, subscription name and first headline`() {
        val window = h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/windows/${FakeSeed.WINDOW_ID}/matches")
        val name =
            h.get("news-subscriptions").items.single { it.s("id") == FakeSeed.SUBSCRIPTION_ID }.s("name")
        val push = h.backend.seededPush

        assertEquals(name, push.title)
        assertEquals("${window.items.first().s("title")} and ${window.items.size - 1} more", push.body)
        assertEquals(window.items.size, push.matchedCount)
    }

    @Test
    fun `the seeded push window opens real data`() {
        val r = h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/windows/${FakeSeed.WINDOW_ID}/matches")
        assertEquals(200, r.code)
        assertEquals("3", r.str("count"))
        val window = r.json.getValue("window")
        assertEquals(FakeSeed.WINDOW_ID, window.s("id"))
        assertEquals("3", window.s("matched_count"))
        assertTrue(window.s("window_start_at") < window.s("window_end_at"))
        assertEquals(
            listOf(
                "Ransomware group claims breach of regional hospital network",
                "Hospital chain confirms outage after unauthorised network access",
                "Pharmaceutical distributor discloses data theft after extortion demand",
            ),
            r.items.map { it.s("title") },
        )
        // Each card opens as a story through endpoint 12.
        r.items.forEach { assertEquals(200, h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/matches/${it.s("activity_key")}").code) }

        assertEquals(404, h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/windows/00000000-0000-0000-0000-000000000000/matches").code)
        assertEquals(404, h.get("news-subscriptions/${FakeSeed.ALL_SUBSCRIPTION_ID}/windows/${FakeSeed.WINDOW_ID}/matches").code)
        val paged = h.get("news-subscriptions/${FakeSeed.SUBSCRIPTION_ID}/windows/${FakeSeed.WINDOW_ID}/matches", "limit" to "2", "offset" to "2")
        assertEquals(1, paged.items.size)
    }

    @Test
    fun `devices upsert by token, revoke, and validate`() {
        val body = """{"platform":"android","fcm_token":"tok-1","device_label":"Test Pixel"}"""
        val first = h.post("notification-devices", body)
        assertEquals(200, first.code)
        assertEquals("null", first.json.getValue("revoked_at").toString())
        val again = h.post("notification-devices", """{"platform":"android","fcm_token":"tok-1"}""")
        assertEquals(first.str("id"), again.str("id"), "same token, same device")
        assertEquals("Test Pixel", again.str("device_label"))

        val revoked = h.delete("notification-devices/${first.str("id")}")
        assertEquals(200, revoked.code)
        assertEquals("revoked", revoked.str("status"))
        val reregistered = h.post("notification-devices", body)
        assertEquals(first.str("id"), reregistered.str("id"))
        assertEquals("null", reregistered.json.getValue("revoked_at").toString(), "registering again un-revokes")

        assertEquals(404, h.delete("notification-devices/missing").code)
        assertEquals("platform", h.post("notification-devices", """{"platform":"palm","fcm_token":"t"}""").str("field"))
        assertEquals("fcm_token", h.post("notification-devices", """{"platform":"ios"}""").str("field"))
    }
}
