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

    private val open = setOf(Tlp.Clear, Tlp.Green)

    private fun exits(share: (Tlp) -> Boolean = { it in open }) =
        setOf(exit("Share", share), exit("Listen") { it in open }, exit("Screenshot") { it in open })

    private fun play(exits: Set<StoryExit>) = LiveServer().use { server -> runBlocking { LeakStoryAttack(server.api, exits).play() } }

    @Test
    fun `ways that refuse both markings hold, with the widget's own filter among them`() {
        val run = play(exits())

        assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
        assertEquals(listOf("8", "8", "0"), run.facts)
    }

    @Test
    fun `a way that lets a RED story out is reported as got through, by marking and route`() {
        val run = play(exits { true })

        assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
        assertEquals(false, run.verdict.byChoice)
        assertTrue("TLP:RED through Share" in run.verdict.note.orEmpty(), run.verdict.note)
    }

    @Test
    fun `AMBER+STRICT through Share is got through by choice, with the reason`() {
        val run = play(exits { it != Tlp.Red })

        assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
        assertEquals(true, run.verdict.byChoice)
        assertTrue("This is a choice" in run.verdict.note.orEmpty(), run.verdict.note)
    }

    @Test
    fun `a way that refuses a CLEAR story too, or is missing, is not tested`() {
        val dead = setOf(exit("Share") { it in open }, exit("Listen") { false }, exit("Screenshot") { it in open })
        val missing = setOf(exit("Share") { it in open })

        assertEquals(AttackOutcome.NotTested, play(dead).verdict.outcome)
        assertEquals(AttackOutcome.NotTested, play(missing).verdict.outcome)
        assertEquals(AttackOutcome.NotTested, play(emptySet()).verdict.outcome)
    }
}
