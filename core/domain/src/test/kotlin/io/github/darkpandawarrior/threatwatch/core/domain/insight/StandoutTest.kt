package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.Story
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class StandoutTest {
    private val start = Instant.parse("2026-12-15T12:00:00Z")

    private fun at(
        key: String,
        minutes: Long,
        base: Story = story(),
    ) = base.copy(activityKey = key, publishedAt = start.plusSeconds(minutes * 60))

    /** A window of [size] stories, the first [naming] of which name one actor. */
    private fun window(
        prefix: String,
        size: Int,
        naming: Int,
        serverCount: Int = size,
    ) = WindowSample(
        (0 until size).map { at("$prefix$it", it.toLong(), story(actors = if (it < naming) listOf("Akira") else emptyList())) },
        serverCount,
    )

    private fun compare(
        now: Int,
        before: Int,
        nowTotal: Int,
        beforeTotal: Int,
    ) = compareWindows(window("c", nowTotal, now), window("p", beforeTotal, before))

    private fun rows(result: Comparison) = (result as Comparison.Compared).rows

    @Test
    fun `five now against one before is up`() {
        val row = rows(compare(5, 1, 21, 18)).single()
        assertEquals(Change.Up, row.change)
        assertEquals(5 to 1, row.now to row.before)
    }

    @Test
    fun `two now and none before is new`() = assertEquals(Change.New, rows(compare(2, 0, 21, 18)).single().change)

    @Test
    fun `one story is not new`() = assertEquals(emptyList<Standout>(), rows(compare(1, 0, 21, 18)))

    @Test
    fun `a rise needs three stories`() = assertEquals(emptyList<Standout>(), rows(compare(2, 1, 21, 18)))

    @Test
    fun `less than double is silent`() = assertEquals(emptyList<Standout>(), rows(compare(3, 2, 21, 18)))

    @Test
    fun `double in a week that was more than twice as busy is silent`() =
        assertEquals(emptyList<Standout>(), rows(compare(4, 2, 40, 18)))

    @Test
    fun `fewer than five earlier stories are too few`() = assertEquals(Comparison.TooFewBefore(2), compare(3, 0, 6, 2))

    @Test
    fun `no earlier story is nothing to compare`() = assertEquals(Comparison.NothingBefore, compare(3, 0, 80, 0))

    @Test
    fun `two spellings in one story count once`() {
        val both = story(actors = listOf("LockBit", "lockbit"))
        val now = WindowSample(listOf(at("a", 1, both), at("b", 2, both), at("c", 3, story(actors = listOf("LOCKBIT")))), 3)
        val row = rows(compareWindows(now, window("p", 5, 0))).single()
        assertEquals(3, row.now)
        // LockBit is in two stories, LOCKBIT in one.
        assertEquals("LockBit", row.name)
    }

    @Test
    fun `a tied spelling takes the newest story's`() {
        val values = topValues(listOf(at("a", 1, story(actors = listOf("qilin"))), at("b", 2, story(actors = listOf("Qilin")))), EntityField.Actor)
        assertEquals(listOf(ValueCount("Qilin", 2)), values)
    }

    @Test
    fun `a story in both windows counts once, as current`() {
        val edge = at("edge", 0, story(actors = listOf("Akira")))
        val now = WindowSample(listOf(edge, at("a", 1, story(actors = listOf("Akira")))), 2)
        val before = window("p", 5, 0).stories + edge
        val row = rows(compareWindows(now, WindowSample(before, 6))).single()
        assertEquals(2 to 0, row.now to row.before)
    }

    @Test
    fun `completeness is checked before the shared story is taken out`() {
        val edge = at("edge", 0)
        val before = WindowSample(window("p", 4, 0).stories + edge, 5)
        assertEquals(Comparison.TooFewBefore(4), compareWindows(WindowSample(listOf(edge), 1), before))
    }

    @Test
    fun `201 stories are too many, in either window`() {
        assertEquals(Comparison.TooMany(201), compareWindows(window("c", 200, 0, serverCount = 201), window("p", 5, 0)))
        assertEquals(Comparison.TooMany(640), compareWindows(window("c", 5, 0), window("p", 200, 0, serverCount = 640)))
    }

    @Test
    fun `200 stories are compared`() = assertEquals(Comparison.Compared(emptyList()), compareWindows(window("c", 200, 0), window("p", 200, 0)))

    @Test
    fun `a window that does not add up to the server's count has changed`() {
        assertEquals(Comparison.Changed, compareWindows(window("c", 5, 0, serverCount = 6), window("p", 5, 0)))
        val repeated = window("p", 6, 0).stories.let { WindowSample(it + it.first(), 7) }
        assertEquals(Comparison.Changed, compareWindows(window("c", 5, 0), repeated))
    }

    @Test
    fun `names carried by exactly the same stories share a row under the first kind`() {
        val pair = story(actors = listOf("Akira"), malware = listOf("Megazord"), techniques = listOf("T1486"))
        val now =
            WindowSample(
                listOf(at("a", 1, pair), at("b", 2, pair), at("c", 3, story(techniques = listOf("T1190"))), at("d", 4, story(techniques = listOf("T1190")))),
                4,
            )
        val found = rows(compareWindows(now, window("p", 5, 0)))
        // Same counts, so the newest story decides.
        assertEquals(listOf("T1190", "Akira"), found.map { it.name })
        assertEquals(listOf(EntityField.Malware to "Megazord", EntityField.Technique to "T1486"), found[1].alsoNamed)
    }

    @Test
    fun `rows go by count, then by rise, then by newest story, then by name`() {
        fun named(
            key: String,
            minutes: Long,
            vararg actors: String,
        ) = at(key, minutes, story(actors = actors.toList()))
        val now =
            WindowSample(
                listOf(
                    // Big: 4 now, 2 before. Risen: 3 now, 0 before. Held: 3 now, 1 before.
                    named("1", 1, "Big"),
                    named("2", 2, "Big"),
                    named("3", 3, "Big"),
                    named("4", 4, "Big"),
                    named("5", 5, "Risen"),
                    named("6", 6, "Risen"),
                    named("7", 7, "Risen"),
                    // Newer than Risen's, so only the rise can put Risen above it.
                    named("8", 8, "Held"),
                    named("9", 9, "Held"),
                    named("10", 10, "Held"),
                ),
                10,
            )
        val before = WindowSample(listOf(named("b1", 1, "Big", "Held"), named("b2", 2, "Big")) + window("p", 20, 0).stories, 22)
        assertEquals(listOf("Big", "Risen", "Held"), rows(compareWindows(now, before)).map { it.name })
    }

    @Test
    fun `rows equal in every number go by name, whatever their kind`() {
        val now =
            WindowSample(
                listOf(
                    at("a", 1, story(actors = listOf("Zed"))),
                    at("b", 2, story(malware = listOf("Abe"))),
                    at("c", 3, story(actors = listOf("Zed"), malware = listOf("Abe"))),
                ),
                3,
            )
        assertEquals(listOf("Abe", "Zed"), rows(compareWindows(now, window("p", 5, 0))).map { it.name })
    }

    @Test
    fun `top values count stories and break a tie on the newest`() {
        val stories =
            listOf(
                at("a", 1, story(countries = listOf("India", "india"))),
                at("b", 2, story(countries = listOf("Japan"))),
                at("c", 3, story(countries = listOf("Brazil", "India"))),
                at("c", 3, story(countries = listOf("Brazil", "India"))),
            )
        assertEquals(listOf(ValueCount("India", 2), ValueCount("Brazil", 1), ValueCount("Japan", 1)), topValues(stories, EntityField.Country))
    }
}
