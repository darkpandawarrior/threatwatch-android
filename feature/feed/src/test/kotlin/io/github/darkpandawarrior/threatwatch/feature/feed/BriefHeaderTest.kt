package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class BriefHeaderTest {
    @get:Rule val rule = createComposeRule()

    private val since = Instant.parse("2026-12-22T09:10:00Z")

    private fun ready(vararg lines: BriefLine) =
        BriefUi.Ready(since, lines.toList(), removed = 0, AskSource.Rules, fresh = 2, stories = listOf(story("a"), story("b")).associateBy { it.activityKey })

    private fun height() = rule.onNodeWithTag("brief").fetchSemanticsNode().size.height

    @Test
    fun nothingUnderTheSentenceMovesWhenTheAnswerArrives() {
        var brief by mutableStateOf<BriefUi>(BriefUi.Loading)
        val host = rule.setScreen { Surface { BriefHeader(brief, onOpenStory = {}) } }
        Variant.entries.forEach { variant ->
            host.variant = variant
            brief = BriefUi.Loading
            rule.waitForIdle()
            val loading = height()
            val answers =
                listOf(
                    BriefUi.FirstVisit,
                    BriefUi.NothingNew(since),
                    BriefUi.NotReached,
                    BriefUi.SignedOut,
                    ready(BriefLine("2 new stories since you last looked.", listOf("a", "b"))),
                )
            answers.forEach {
                brief = it
                rule.waitForIdle()
                assertEquals(loading, height(), "$it in $variant")
            }
        }
    }

    @Test
    fun aSentenceAboutOneStoryOpensIt() {
        var opened: Story? = null
        rule.setScreen { BriefHeader(ready(BriefLine("Qilin hit a clinic.", listOf("b"))), onOpenStory = { opened = it }) }

        rule.onNodeWithText("Qilin hit a clinic.", substring = true).performFirstLinkClick()

        assertEquals("b", opened?.activityKey)
    }

    @Test
    fun aSentenceAboutSeveralStoriesListsThemFirst() {
        var opened: Story? = null
        rule.setScreen { BriefHeader(ready(BriefLine("Two clinics were hit.", listOf("a", "b"))), onOpenStory = { opened = it }) }

        rule.onNodeWithText("Two clinics were hit.", substring = true).performFirstLinkClick()
        rule.onNodeWithText("Title a").assertIsDisplayed()
        rule.onNodeWithText("Title b").performClick()

        assertEquals("b", opened?.activityKey)
    }
}
