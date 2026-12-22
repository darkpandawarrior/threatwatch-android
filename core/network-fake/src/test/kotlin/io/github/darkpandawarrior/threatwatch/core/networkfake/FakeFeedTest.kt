package io.github.darkpandawarrior.threatwatch.core.networkfake

import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FakeFeedTest {
    private lateinit var h: Harness
    private val total get() = h.store.stories.size

    @Before fun setUp() { h = Harness() }

    @After fun tearDown() = h.close()

    @Test
    fun `seed has at least 70 stories over 30 days across all 7 sections with realistic fields`() {
        assertTrue(total >= 70, "seeded $total stories")
        assertEquals(7, h.store.stories.map { it.sectionKey }.toSet().size)
        val oldest = h.store.stories.minOf { it.publishedAt }
        assertTrue(oldest.isAfter(h.clock.now.minusSeconds(31L * 24 * 3600)), "all within 31 days")
        assertTrue(h.store.stories.all { it.title.length > 25 && !it.title.contains("{") && !it.title.contains("lorem", true) })
        assertEquals(total, h.store.stories.map { it.title }.toSet().size, "titles are unique")
        assertEquals(total, h.store.stories.map { it.key }.toSet().size)
        assertTrue(h.store.stories.any { it.isRansomware } && h.store.stories.any { it.cves.isNotEmpty() })
    }

    // The numbers the README and the reviewer guide state.
    @Test
    fun `80 stories are seeded and 56 more are published while the app runs, each with its own summary line`() {
        val seeded = seedStories(h.clock.now)
        val published = storiesToPublish(seeded)
        assertEquals(80, seeded.size)
        assertEquals(56, published.size)
        val repeated = (seeded + published).groupingBy { it.atAGlance }.eachCount().filterValues { it > 1 }.keys
        assertEquals(emptyList(), published.filter { it.atAGlance in repeated }.map { it.atAGlance })
    }

    @Test
    fun `seed is deterministic for a given clock`() {
        val a = seedStories(h.clock.now)
        val b = seedStories(h.clock.now)
        assertEquals(a, b)
    }

    @Test
    fun `paging math at the boundaries`() {
        val first = h.get("cyber-news")
        assertEquals(200, first.code)
        assertEquals(total.toString(), first.str("count"))
        assertEquals("20", first.str("size"))
        assertEquals("1", first.str("page"))
        assertEquals(((total + 19) / 20).toString(), first.str("total_pages"))
        assertEquals("true", first.str("has_next"))
        assertEquals("false", first.str("has_previous"))
        assertEquals("false", first.str("is_expand"))
        assertEquals(20, first.items.size)

        val lastOffset = (total - 1) / 20 * 20
        val last = h.get("cyber-news", "offset" to "$lastOffset")
        assertEquals("false", last.str("has_next"))
        assertEquals("true", last.str("has_previous"))
        assertEquals(total - lastOffset, last.items.size)
        assertEquals("${lastOffset / 20 + 1}", last.str("page"))

        val exactEnd = h.get("cyber-news", "limit" to "10", "offset" to "${total - 10}")
        assertEquals("false", exactEnd.str("has_next"), "offset + limit == count has no next page")
        assertEquals(10, exactEnd.items.size)

        val pastEnd = h.get("cyber-news", "offset" to "$total")
        assertEquals(0, pastEnd.items.size)

        assertEquals(50, h.get("cyber-news", "limit" to "50").items.size)
    }

    @Test
    fun `limit and offset out of range are 422 with the field named`() {
        for ((name, value) in listOf("limit" to "0", "limit" to "51", "limit" to "x", "offset" to "-1", "offset" to "10001")) {
            val r = h.get("cyber-news", name to value)
            assertEquals(422, r.code, "$name=$value")
            assertEquals(name, r.str("field"))
        }
    }

    @Test
    fun `is_expand switches cards to full stories`() {
        val r = h.get("cyber-news", "is_expand" to "true", "limit" to "2")
        assertEquals("true", r.str("is_expand"))
        val story = r.items.first()
        assertNotNull(story.jsonObjectOrNull("summary"))
        assertTrue(story.toString().contains("\"icounter_observation\""), "wire name preserved")
        assertTrue(story.toString().contains("how_the_attack_works"))
    }

    @Test
    fun `newest first`() {
        val dates = h.get("cyber-news", "limit" to "50").items.map { it.s("published_ts") }
        assertEquals(dates.sortedDescending(), dates)
    }

    @Test
    fun `every documented filter narrows the feed like a direct filter over the data`() {
        val stories = h.store.stories
        fun check(param: String, value: String, expected: Int) {
            val r = h.get("cyber-news", param to value, "limit" to "50")
            assertEquals(200, r.code, "$param=$value")
            assertEquals(expected, r.str("count")!!.toInt(), "$param=$value")
            assertTrue(expected > 0, "fixture should exercise $param")
        }
        val s = stories.first { it.actorNames.isNotEmpty() && it.cves.isNotEmpty() && it.products.isNotEmpty() && it.tools.isNotEmpty() }
        check("section_key", s.sectionKey, stories.count { it.sectionKey == s.sectionKey })
        check("actor_names", s.actorNames[0], stories.count { s.actorNames[0] in it.actorNames })
        check("malware", s.malware[0], stories.count { s.malware[0] in it.malware })
        check("tools", s.tools[0], stories.count { s.tools[0] in it.tools })
        check("techniques", s.techniques[0], stories.count { s.techniques[0] in it.techniques })
        check("cves", s.cves[0], stories.count { s.cves[0] in it.cves })
        check("vendors", s.vendors[0], stories.count { s.vendors[0] in it.vendors })
        check("products", s.products[0], stories.count { s.products[0] in it.products })
        check("target_sectors", s.targetSectors[0], stories.count { s.targetSectors[0] in it.targetSectors })
        check("target_countries", s.targetCountries[0], stories.count { s.targetCountries[0] in it.targetCountries })
        check("source", s.source, stories.count { it.source == s.source })
        check("confidence", s.confidence, stories.count { it.confidence == s.confidence })
        check("tlp", s.tlp, stories.count { it.tlp == s.tlp })
        check("is_ransomware", "true", stories.count { it.isRansomware })
        check("is_ransomware", "false", stories.count { !it.isRansomware })
        check("has_actor", "true", stories.count { it.actorNames.isNotEmpty() })
        check("has_actor", "false", stories.count { it.actorNames.isEmpty() })
    }

    @Test
    fun `matching is case-insensitive, repeated params are OR-ed and different filters are AND-ed`() {
        val stories = h.store.stories
        val a = stories.first { it.sectionKey == "ransomware_activity" }.actorNames.first()
        val lower = h.get("cyber-news", "actor_names" to a.lowercase(), "limit" to "50")
        assertEquals(stories.count { s -> s.actorNames.any { it.equals(a, true) } }, lower.str("count")!!.toInt())

        val either = h.call("GET", "cyber-news", listOf("section_key" to "ransomware_activity", "section_key" to "notable_vulnerabilities", "limit" to "50"))
        assertEquals(stories.count { it.sectionKey in setOf("ransomware_activity", "notable_vulnerabilities") }, either.str("count")!!.toInt())

        val both = h.get("cyber-news", "section_key" to "ransomware_activity", "is_ransomware" to "true", "tlp" to "Clear", "limit" to "50")
        assertEquals(stories.count { it.sectionKey == "ransomware_activity" && it.isRansomware && it.tlp == "Clear" }, both.str("count")!!.toInt())
    }

    @Test
    fun `published_from and published_to bound the window, accepting timestamps and dates`() {
        val cut = h.clock.now.minusSeconds(10L * 24 * 3600)
        val recent = h.get("cyber-news", "published_from" to cut.toString(), "limit" to "50")
        assertEquals(h.store.stories.count { !it.publishedAt.isBefore(cut) }, recent.str("count")!!.toInt())
        val older = h.get("cyber-news", "published_to" to cut.toString(), "limit" to "50")
        assertEquals(h.store.stories.count { !it.publishedAt.isAfter(cut) }, older.str("count")!!.toInt())
        assertEquals(200, h.get("cyber-news", "published_from" to "2026-12-01", "published_to" to "2026-12-31").code)
        assertEquals("published_from", h.get("cyber-news", "published_from" to "yesterday").str("field"))
    }

    @Test
    fun `the filter set the app sends narrows count and pages together`() {
        val stories = h.store.stories
        val from = h.clock.now.minusSeconds(14L * 24 * 3600)
        val expected =
            stories.filter {
                it.isRansomware && it.tlp in setOf("Clear", "Amber") && it.confidence in setOf("High", "Medium") && !it.publishedAt.isBefore(from)
            }
        assertTrue(expected.size in 1 until total, "fixture should narrow, not empty: ${expected.size}")
        val r =
            h.call(
                "GET",
                "cyber-news",
                listOf(
                    "is_ransomware" to "true",
                    "tlp" to "Clear",
                    "tlp" to "Amber",
                    "tlp" to "Amber+Strict",
                    "confidence" to "High",
                    "confidence" to "Medium",
                    "published_from" to from.toString(),
                    "limit" to "50",
                ),
            )
        assertEquals(expected.size, r.str("count")!!.toInt())
        assertEquals(expected.map { it.key }.take(50), r.items.map { it.s("activity_key") })
    }

    @Test
    fun `q searches title, at a glance and summary, case-insensitively`() {
        val story = h.store.stories.first { it.sectionKey == "notable_vulnerabilities" }
        val byTitle = h.get("cyber-news", "q" to story.title.substring(0, 25).uppercase(), "limit" to "50")
        assertTrue(byTitle.items.any { it.s("activity_key") == story.key })

        // A phrase that is only in summaries.
        val phrase = "further arrests are possible"
        val bySummary = h.get("cyber-news", "q" to phrase, "limit" to "50")
        val expected = h.store.stories.count { phrase in it.summary }
        assertTrue(expected > 0)
        assertEquals(expected, bySummary.items.size)

        assertEquals(0, h.get("cyber-news", "q" to "zzzz-no-such-text").items.size)
    }

    @Test
    fun `q finds a CVE id, an actor or a malware that no text of the story prints`() {
        fun FakeStory.prose() = "$title $atAGlance $summary"
        listOf<(FakeStory) -> List<String>>({ it.cves }, { it.actorNames }, { it.malware }).forEach { names ->
            val (story, name) =
                h.store.stories.firstNotNullOf { s ->
                    names(s).firstOrNull { !s.prose().contains(it, ignoreCase = true) }?.let { s to it }
                }
            val found = h.get("cyber-news", "q" to name.lowercase(), "limit" to "50")
            assertTrue(found.items.any { it.s("activity_key") == story.key }, "searching $name")
        }
    }

    @Test
    fun `every story has its own at a glance line, which the summary does not repeat`() {
        val stories = h.store.stories
        // With the story's own names taken out, one sentence with blanks filled in would collapse to a few.
        val shapes =
            stories.map { s ->
                (s.targetSectors + s.targetCountries + s.malware + s.actorNames + s.tools)
                    .fold(s.atAGlance) { line, name -> line.replace(name, "", ignoreCase = true) }
            }
        assertEquals(stories.size, shapes.toSet().size)
        stories.forEach { assertTrue(it.atAGlance !in it.summary, it.title) }
    }

    @Test
    fun `headlines agree with the facts the story carries`() {
        val stories = h.store.stories
        fun titled(part: String) = stories.single { part in it.title }
        assertEquals(listOf("Retail"), titled("payment-card skimmer").targetSectors)
        assertEquals(listOf("Transportation"), titled("Airline reports").targetSectors)
        assertEquals(listOf("Education"), titled("University suspends").targetSectors)
        assertTrue(titled("Decryption keys").malware.single() in setOf("LockBit 3.0", "ALPHV", "Akira", "Play", "RansomHub", "Medusa", "Cl0p"))
        assertTrue(titled("Wiper malware").malware.single() in setOf("CaddyWiper", "HermeticWiper"))
        // No named company is said to have been breached.
        assertTrue(titled("support-portal breach").vendors.isEmpty())
        // A story with no actor that names no malware carries none.
        assertTrue(titled("payment-card skimmer").let { it.actorNames.isNotEmpty() || it.malware.isEmpty() })
    }

    @Test
    fun `story by key, card form, and 404`() {
        val s = h.store.stories[5]
        val full = h.get("cyber-news/${s.key}")
        assertEquals(200, full.code)
        assertEquals(s.title, full.str("title"))
        assertEquals(s.sourceUrl, full.str("source_url"))
        val card = h.get("cyber-news/${s.key}", "is_expand" to "false")
        assertEquals(null, card.str("summary"))
        assertEquals(s.title, card.str("title"))
        assertEquals(404, h.get("cyber-news/nope:nothing").code)
    }

    @Test
    fun `sections sorting`() {
        val alpha = h.get("cyber-news/sections").items.map { it.s("label") }
        assertEquals(7, alpha.size)
        assertEquals(alpha.sortedBy { it.lowercase() }, alpha)
        val newest = h.get("cyber-news/sections", "sort" to "desc").items.map { it.s("key") }
        val expected = h.store.stories.map { it.sectionKey }.distinct() // already newest-first
        assertEquals(expected, newest)
        assertEquals(newest.reversed(), h.get("cyber-news/sections", "sort" to "asc").items.map { it.s("key") })
        assertEquals(422, h.get("cyber-news/sections", "sort" to "sideways").code)
    }

    @Test
    fun `filter options for all nine fields, prefix search and sort`() {
        for (field in FILTER_FIELDS) {
            val r = h.get("cyber-news/filter-options", "field" to field)
            assertEquals(200, r.code, field)
            assertTrue(r.items.isNotEmpty(), field)
        }
        val categories = h.get("cyber-news/filter-options", "field" to "categories").items
        assertEquals(7, categories.size)
        assertTrue(categories.any { it.s("value") == "incidents_and_breaches" && it.s("label") == "Incidents and Breaches" })

        val inCountries = h.get("cyber-news/filter-options", "field" to "target_countries", "q" to "in").items.map { it.s("value") }.sorted()
        assertEquals(listOf("India", "Indonesia"), inCountries)

        val asc = h.get("cyber-news/filter-options", "field" to "target_countries", "sort" to "asc").items.map { it.s("value") }
        val desc = h.get("cyber-news/filter-options", "field" to "target_countries", "sort" to "desc").items.map { it.s("value") }
        assertEquals(asc.toSet(), desc.toSet())
        assertEquals(asc.first(), desc.last())

        assertEquals("field", h.get("cyber-news/filter-options").str("field"))
        assertEquals(422, h.get("cyber-news/filter-options", "field" to "colour").code)
    }
}

private fun kotlinx.serialization.json.JsonElement.jsonObjectOrNull(name: String) =
    (this as? kotlinx.serialization.json.JsonObject)?.get(name)
