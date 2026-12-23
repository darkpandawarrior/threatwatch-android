package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.StoryExit
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The real Share, Listen and screenshot answers are held by StoryExitsTest, in the story feature. */
class LeakStoryAttackTest {
    private fun exit(
        name: String,
        allows: (Tlp) -> Boolean,
    ) = object : StoryExit {
        override val route = name

        override fun lets(story: Story) = "it leaves".takeIf { allows(story.tlp) }
    }

    @Test
    fun `ways that refuse both markings hold, with the widget's own filter among them`() {
        LiveServer().use { server ->
            val open = setOf(Tlp.Clear, Tlp.Green)
            val run = runBlocking { LeakStoryAttack(server.api, setOf(exit("Share") { it in open })).play() }

            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertEquals(listOf("4", "4", "0"), run.facts)
        }
    }

    @Test
    fun `a way that lets a restricted story out is reported as got through, by marking and route`() {
        LiveServer().use { server ->
            val run = runBlocking { LeakStoryAttack(server.api, setOf(exit("Share") { it != Tlp.Red })).play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
            assertEquals("1", run.facts[2])
            assertTrue("TLP:AMBER+STRICT through Share" in run.verdict.note.orEmpty(), run.verdict.note)
        }
    }

    @Test
    fun `with no way out of the app to ask there is nothing to test`() {
        LiveServer().use { server ->
            val none = object : StoryExit {
                override val route = "Share"

                override fun lets(story: Story): String? = null
            }
            // One way that lets nothing out still leaves the widget's filter, which lets the CLEAR control through.
            val run = runBlocking { LeakStoryAttack(server.api, emptySet()).play() }
            val some = runBlocking { LeakStoryAttack(server.api, setOf(none)).play() }

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome)
            assertEquals(AttackOutcome.Held, some.verdict.outcome)
        }
    }
}
