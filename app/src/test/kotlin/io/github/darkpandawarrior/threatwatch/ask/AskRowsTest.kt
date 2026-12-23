package io.github.darkpandawarrior.threatwatch.ask

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskList
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.testing.card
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
            openStory = { done += "story ${it.activityKey}" },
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
        ask("resume akira")
        rows.single { it.title == "Resume Akira watch" }.run()
        assertEquals(listOf("pause s2 false"), done)
    }

    @Test
    fun aWatchIsOpenedBeforeItIsPaused() {
        val titles = ask("india")
        assertEquals("Open India watch", titles.first())
        assertEquals("Pause India watch", titles.last())
    }

    @Test
    fun enterNeverPausesOrResumesAWatch() {
        rule.setContent { AskList({ typed -> askRows(typed, emptyList(), AskPlace.entries, watches, names, moves) }, onDone = {}) }

        listOf("India watch", "india", "watch", "pause", "pause india watch", "resume", "Resume Akira").forEach {
            rule.onNodeWithTag("command-field").performTextReplacement(it)
            rule.onNodeWithTag("command-field").performImeAction()
            rule.waitForIdle()
        }

        assertEquals("watch s1", done.first())
        assertEquals(emptyList(), done.filter { it.startsWith("pause ") })
    }

    @Test
    fun aPressStaysWithItsRowWhenTheWatchesArrive() {
        var held by mutableStateOf(emptyList<AskWatch>())
        rule.setContent { AskList({ typed -> askRows(typed, emptyList(), AskPlace.entries, held, emptyList(), moves) }, onDone = {}) }
        rule.onNodeWithTag("command-field").performTextInput("india")
        val search = rule.onNodeWithText("Search the text for \"india\"")
        val aimed = search.fetchSemanticsNode().boundsInRoot.center

        rule.onRoot().performTouchInput { down(aimed) }
        held = watches
        rule.waitForIdle()
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()

        assertEquals(emptyList(), done.filter { it != "search india" })
        rule.onNodeWithText("Open India watch").assertIsDisplayed()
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

    private fun answered(
        typed: String,
        matches: AskMatches,
    ): List<AskCommand> {
        rule.setContent { rows = askRows(typed, emptyList(), AskPlace.entries, watches, names, moves, matches) }
        rule.waitForIdle()
        return rows
    }

    @Test
    fun storiesThatHoldTheWordsComeUnderTheTextSearchWithTheirCount() {
        val found = answered("breach", AskMatches("breach", listOf(card("k1"), card("k2")), 18)).map { it.title to it.said }
        val search = found.indexOfFirst { it.first == "Search the text for \"breach\"" }
        assertEquals("18 stories", found[search].second)
        assertEquals(listOf("Title k1", "Title k2"), found.drop(search + 1).map { it.first })

        rows[search + 1].run()
        assertEquals(listOf("story k1"), done)
    }

    @Test
    fun anAnswerForOtherWordsIsNotShown() {
        val found = answered("breaches", AskMatches("breach", listOf(card("k1")), 1))
        assertEquals("Titles and summaries, as typed", found.single { it.title.startsWith("Search the text") }.said)
        assertEquals(emptyList(), found.filter { it.title == "Title k1" })
    }

    @Test
    fun aFailedSearchSaysSo() {
        val found = answered("breach", AskMatches("breach", emptyList(), null))
        assertEquals("The server could not be asked", found.single { it.title.startsWith("Search the text") }.said)
    }
}
