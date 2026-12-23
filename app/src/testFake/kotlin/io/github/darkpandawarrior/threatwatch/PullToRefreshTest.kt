package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The reader's own pull on the feed: the finger drags the list, one request goes out and the spinner ends. */
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class PullToRefreshTest : RealAppTest("Feed") {
    @Test
    fun `a pull asks once, puts the new story at the top and takes the spinner away`() {
        loaded()
        val stories = storyCount()
        val first = firstStory()
        entry.backend().publishNow()
        val mark = lastRequest()

        val started = pull()
        await(SPINNER)
        assertSpinnerEnds(started)

        await(hasText("${stories + 1} stories"))
        assertNotEquals(first, firstStory(), "the new story is at the top")
        assertEquals(1, headRequestsSince(mark).size, "one pull, one request for the head of the feed")
    }

    @Test
    fun `a pull that fails takes the spinner away, keeps the list and says so`() {
        loaded()
        val first = firstStory()
        entry.backend().update { it.copy(failureMode = FailureMode.ServerError, failureScope = FailureScope.Always) }
        val mark = lastRequest()

        // The server refuses at once, so the spinner may be up for less than one look at the screen.
        val started = pull()

        await(hasText("Showing what is already loaded", substring = true))
        await(hasText("NOT UPDATED"))
        assertSpinnerEnds(started)
        assertEquals(first, firstStory())
        assertEquals(listOf<Int?>(500), headRequestsSince(mark).map { it.status })
    }

    /** The list is up and the first check has answered, so no check of the app's own is due during the test. */
    private fun loaded() {
        await(hasTestTag("feed-story"))
        await(hasText("Checked", substring = true))
        await(COUNT)
    }

    /** Drags the list down with the finger and says when. */
    private fun pull(): Long {
        val started = rule.mainClock.currentTime
        // The finger goes on past the foot of the list: under a tall header the list alone is shorter than a pull.
        rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("feed-story"))).performTouchInput { swipeDown(endY = top + PULL_PX) }
        return started
    }

    /** The spinner also gives up by itself after twenty seconds; an answered pull is over well before that. */
    private fun assertSpinnerEnds(started: Long) {
        awaitGone(SPINNER)
        assertTrue(rule.mainClock.currentTime - started < SPINNER_GIVES_UP_MS, "the spinner ended with the load")
    }

    private fun headRequestsSince(mark: Long) = requestsSince(mark).filter { "cyber-news?" in it.url && "offset=0" in it.url }

    private fun firstStory(): String =
        rule.onAllNodesWithTag("feed-story").onFirst().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" | ") { it.text }

    private fun storyCount(): Int =
        rule
            .onNode(COUNT)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .first()
            .text
            .substringBefore(' ')
            .toInt()

    private companion object {
        const val SPINNER_GIVES_UP_MS = 20_000L
        const val PULL_PX = 500f

        /** The header's "80 stories"; the Ask bar says "Search, ask, or jump to a name". */
        val COUNT = SemanticsMatcher("a story count") { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { STORY_COUNT.matches(it.text) } }
        val STORY_COUNT = Regex("\\d+ stories")

        /** The pull indicator while it turns; a page being added at the foot of the list is not it. */
        val SPINNER = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate) and !hasAnyAncestor(hasScrollToIndexAction())
    }
}
