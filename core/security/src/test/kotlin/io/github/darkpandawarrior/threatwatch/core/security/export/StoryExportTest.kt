package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal fun story(
    key: String,
    tlp: Tlp = Tlp.Green,
    title: String = "Story $key",
    actors: List<String> = emptyList(),
    malware: List<String> = emptyList(),
    techniques: List<String> = emptyList(),
    cves: List<String> = emptyList(),
    tools: List<String> = emptyList(),
    url: String? = "https://example.org/$key",
    at: Instant = Instant.parse("2026-12-20T08:30:00Z"),
) = Story(
    activityKey = key, title = title, summary = "Summary of $key", source = "rss_feed", sourceUrl = url, tlp = tlp,
    isRansomware = false, actorNames = actors, sectionLabel = "Ransomware", malware = malware, tools = tools,
    techniques = techniques, cves = cves, vendors = emptyList(), products = emptyList(), targetSectors = emptyList(),
    targetCountries = emptyList(), publishedAt = at, analystObservation = null, atAGlance = "", howTheAttackWorks = null,
    readTimeMinutes = 2,
)

class StoryExportTest {
    private fun objects(bundle: String): List<JsonObject> = Json.parseToJsonElement(bundle).jsonObject["objects"]!!.jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.refs(key: String) = (get(key) as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()

    private val mixed =
        listOf(
            story("a", Tlp.Clear, actors = listOf("Akira"), techniques = listOf("T1021.001"), cves = listOf("cve-2026-1234")),
            story("b", Tlp.AmberStrict, actors = listOf("akira"), malware = listOf("LockBit"), tools = listOf("Rclone")),
            story("c", Tlp.Red, actors = listOf("SecretActor")),
            story("d", Tlp.Unknown, actors = listOf("OtherSecret")),
            story("e", Tlp.Amber, url = "javascript:alert(1)"),
        )

    @Test
    fun `red and unreadable markings are counted and never selected`() {
        val selection = selectForExport(mixed + null + story("f", at = Instant.EPOCH), total = 10)

        assertEquals(listOf("a", "b", "e"), selection.stories.map { it.activityKey })
        with(selection.summary) {
            assertEquals(3, included)
            assertEquals(1, amber)
            assertEquals(1, amberStrict)
            assertEquals(1, red)
            assertEquals(1, unmarked)
            assertEquals(2, unread)
            assertEquals(7, loaded)
            assertEquals(10, total)
        }
    }

    @Test
    fun `neither writer writes a blocked story even when handed one`() {
        listOf(csvOf(mixed), stixBundleOf(mixed)).forEach { file ->
            assertFalse("SecretActor" in file)
            assertFalse("OtherSecret" in file)
            assertFalse("Story c" in file)
            assertFalse("Story d" in file)
        }
    }

    @Test
    fun `every csv field is quoted and a formula is made text`() {
        assertEquals("\"a \"\"b\"\", c\r\nd\"", csvField("a \"b\", c\r\nd"))
        listOf("=1+1", "+1", "-1", "@SUM(A1)", "\uFF1D1").forEach {
            assertEquals("\"'$it\"", csvField(it), "for $it")
        }
        // Text that opens with a tab or a line end is made text, and so is the formula after it.
        listOf("\t", "\r", "\n").forEach { assertEquals("\"'$it'=1\"", csvField("$it=1")) }
        assertEquals("\"a=1\"", csvField("a=1"))
        assertEquals("\"\"", csvField(""))
    }

    @Test
    fun `no cell starts like a formula in a spreadsheet that splits on another separator`() {
        assertEquals("\"x;'=HYPERLINK(1);y\"", csvField("x;=HYPERLINK(1);y"))
        assertEquals("\"x;' +1;;'-1\"", csvField("x; +1;;-1"))
        assertEquals("\"x;' \"\"=1\"", csvField("x; \"=1"))
        assertEquals("\"x\r\n'@SUM(A1)\t'\uFF1D1\"", csvField("x\r\n@SUM(A1)\t\uFF1D1"))
        assertEquals("\"a; b-c; d\"", csvField("a; b-c; d"))

        val csv = csvOf(listOf(story("a", title = "x;=1", actors = listOf("Akira", "=cmd"))))
        assertFalse(Regex("[;\\t\\r\\n][ \"]*[=+@-]").containsMatchIn(csv), csv)
    }

    @Test
    fun `csv has a header and one record per allowed story`() {
        val csv = csvOf(listOf(story("a", title = "=HYPERLINK(\"x\")", actors = listOf("-x", "y"), url = "javascript:alert(1)")))
        val lines = csv.split("\r\n")

        assertEquals(3, lines.size)
        assertEquals("", lines.last())
        assertTrue(lines[0].startsWith("\"tlp\",\"published\",\"title\""))
        assertTrue("\"'=HYPERLINK(\"\"x\"\")\"" in lines[1])
        assertTrue("\"'-x; y\"" in lines[1])
        assertFalse("javascript" in csv)
    }

    @Test
    fun `the bundle is structurally sound`() {
        val text = stixBundleOf(mixed)
        val bundle = Json.parseToJsonElement(text).jsonObject
        assertEquals(setOf("type", "id", "objects"), bundle.keys)
        assertEquals("bundle", bundle.text("type"))

        val objects = objects(text)
        val ids = objects.map { it.text("id") }
        assertEquals(ids.size, ids.toSet().size, "ids are unique")
        val id = Regex("([a-z-]+)--[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val stamp = Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z")
        objects.forEach { o ->
            assertEquals(o.text("type"), id.matchEntire(o.text("id"))?.groupValues?.get(1), o.text("id"))
            assertEquals("2.1", o.text("spec_version"))
            assertTrue(stamp.matches(o.text("created")))
            if (o.text("type") != "marking-definition") assertTrue(stamp.matches(o.text("modified")))
            (o.refs("object_refs") + o.refs("object_marking_refs") + listOfNotNull((o["created_by_ref"])?.jsonPrimitive?.content))
                .forEach { assertTrue(it in ids, "$it is referenced and missing") }
            o.values.filterIsInstance<JsonArray>().forEach { assertTrue(it.isNotEmpty(), "STIX lists are never empty") }
        }
    }

    @Test
    fun `reports and names carry what the specification requires`() {
        val objects = objects(stixBundleOf(mixed))
        val byType = objects.groupBy { it.text("type") }

        val reports = byType.getValue("report")
        assertEquals(listOf("Story a", "Story b", "Story e"), reports.map { it.text("name") })
        reports.forEach {
            assertEquals("2026-12-20T08:30:00.000Z", it.text("published"))
            assertTrue(it.refs("object_refs").isNotEmpty())
            assertTrue(it.refs("object_marking_refs").isNotEmpty())
        }
        // One actor however it is capitalised, and a story with no names refers to the producer.
        assertEquals(1, byType.getValue("intrusion-set").size)
        assertEquals(listOf(byType.getValue("identity").single().text("id")), reports[2].refs("object_refs"))
        assertEquals("true", byType.getValue("malware").single().text("is_family"))
        assertEquals("Rclone", byType.getValue("tool").single().text("name"))
        val technique = byType.getValue("attack-pattern").single()["external_references"]!!.jsonArray.single().jsonObject
        assertEquals("mitre-attack", technique.text("source_name"))
        assertEquals("T1021.001", technique.text("external_id"))
        assertEquals("https://attack.mitre.org/techniques/T1021/001/", technique.text("url"))
        val cve = byType.getValue("vulnerability").single()["external_references"]!!.jsonArray.single().jsonObject
        assertEquals("cve", cve.text("source_name"))
        assertEquals("CVE-2026-1234", cve.text("external_id"))
        // The unsafe link of story e is not passed on.
        assertFalse("javascript" in stixBundleOf(mixed))
    }

    @Test
    fun `markings are those of the specification, and strict is never weakened`() {
        val objects = objects(stixBundleOf(mixed))
        val reports = objects.filter { it.text("type") == "report" }.associateBy { it.text("name") }
        val white = "marking-definition--613f2e26-407d-48c7-9eca-b8e91df99dc9"
        val amber = "marking-definition--f88d31f6-486f-44da-b317-01333bde0b82"
        val strict = "marking-definition--939a9414-2ddd-4d32-a0cd-375ea402b003"

        assertEquals(listOf(white), reports.getValue("Story a").refs("object_marking_refs"))
        assertEquals(listOf(amber, strict), reports.getValue("Story b").refs("object_marking_refs"))
        assertEquals(listOf(amber), reports.getValue("Story e").refs("object_marking_refs"))
        // The actor of a CLEAR and a STRICT story takes the stricter marking.
        assertEquals(listOf(amber, strict), objects.single { it.text("type") == "intrusion-set" }.refs("object_marking_refs"))
        assertTrue(objects.none { it.text("id").endsWith("5e57c739-391a-4eb3-b6be-7d15ca92d5ed") }, "no RED definition")
    }

    @Test
    fun `the same stories give the same bytes and ids`() {
        assertEquals(stixBundleOf(mixed), stixBundleOf(mixed))
        val one = objects(stixBundleOf(listOf(story("a")))).single { it.text("type") == "report" }.text("id")
        val again = objects(stixBundleOf(listOf(story("z"), story("a")))).filter { it.text("type") == "report" }.map { it.text("id") }
        assertTrue(one in again)
    }

    @Test
    fun `one id never stands for two different objects in two exports`() {
        val clear = story("b", Tlp.Clear, actors = listOf("Akira"))
        val exports =
            listOf(
                // The same actor under a stricter marking, spelled another way, and the same story edited.
                listOf(story("a", Tlp.Amber, actors = listOf("Akira")), clear),
                listOf(clear),
                listOf(story("b", Tlp.Clear, actors = listOf("AKIRA"))),
                listOf(story("b", Tlp.Clear, title = "New title", actors = listOf("Akira"))),
                listOf(story("b", Tlp.Amber, actors = listOf("Akira"))),
            ).map { objects(stixBundleOf(it)) }

        exports.flatten().groupBy { it.text("id") }.forEach { (id, all) -> assertEquals(1, all.distinct().size, "two contents under $id") }
        // What is written the same way keeps its id.
        fun actor(export: List<JsonObject>) = export.single { it.text("type") == "intrusion-set" }.text("id")
        assertEquals(actor(exports[1]), actor(exports[3]))
    }

    @Test
    fun `uuid version 5 matches the published example`() {
        // python: uuid.uuid5(uuid.NAMESPACE_DNS, "python.org")
        val dns = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
        assertEquals("886313e1-3b8a-5372-9b90-0c9aee199e5d", uuid5(dns, "python.org").toString())
    }

    @Test
    fun `an empty selection leaves the objects out`() {
        assertNull(Json.parseToJsonElement(stixBundleOf(emptyList())).jsonObject["objects"])
    }
}
