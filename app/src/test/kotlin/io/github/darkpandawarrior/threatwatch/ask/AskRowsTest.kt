package io.github.darkpandawarrior.threatwatch.ask

import androidx.compose.ui.test.junit4.createComposeRule
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AskRowsTest {
    @get:Rule val rule = createComposeRule()

    private val done = mutableListOf<String>()
    private val moves =
        AskMoves(
            goTo = { done += "go $it" },
            openWatch = { done += "watch $it" },
            setPaused = { id, _, paused -> done += "pause $id $paused" },
            openName = { field, name -> done += "open $field $name" },
            understand = { done += "understand $it" },
            search = { done += "search $it" },
        )
    private val watches = listOf(AskWatch("s1", "India watch", paused = false), AskWatch("s2", "Akira watch", paused = true))
    private val names = listOf(AskName(EntityField.Actor, "Akira", 3), AskName(EntityField.Cve, "CVE-2026-31337", 1))
    private var words = ""
    private var rows: List<AskCommand> = emptyList()

    private fun ask(typed: String): List<String> {
        words = typed
        rule.setContent { rows = askRows(words, emptyList(), AskPlace.entries, watches, names, moves) }
        rule.waitForIdle()
        return rows.map { it.title }
    }

    private fun first(typed: String) {
        ask(typed)
        rows.first().run()
    }

    @Test
    fun itOpensAScreen() {
        first("settings")
        assertEquals(listOf("go Settings"), done)
    }

    @Test
    fun itPausesOneWatchAndResumesAnother() {
        ask("pause")
        rows.single { it.title == "Pause India watch" }.run()
        rows.single { it.title == "Search the text for \"pause\"" }
        assertEquals(listOf("pause s1 true"), done)
    }

    @Test
    fun aPausedWatchOffersResume() {
        first("resume akira")
        assertEquals(listOf("pause s2 false"), done)
    }

    @Test
    fun itOpensAName() {
        ask("akira")
        rows.single { it.title == "Akira" }.run()
        assertEquals(listOf("open Actor Akira"), done)
    }

    @Test
    fun aCveNoStoryNamesCanStillBeOpened() {
        first("cve-2026-99999")
        assertEquals(listOf("open Cve CVE-2026-99999"), done)
    }

    @Test
    fun wordsThatNameNothingGoToTheEngineAndCanStillBeSearchedAsTheyAre() {
        val typed = "ransomware on hospitals in India this week"
        val titles = ask(typed)
        assertEquals(listOf("Show stories for \"$typed\"", "Search the text for \"$typed\""), titles)
        rows.forEach { it.run() }
        assertEquals(listOf("understand $typed", "search $typed"), done)
    }
}
