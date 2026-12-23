package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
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
                    BriefUi.NothingNew(since = null),
                    BriefUi.NotReached,
                    BriefUi.SignedOut,
                    ready(BriefLine("2 new stories since you last looked.", listOf("a", "b"))),
                    ready(
                        BriefLine("2 new stories, 2 of them about ransomware.", listOf("a", "b")),
                        BriefLine("Qilin is named in 2 of them.", listOf("a", "b")),
                        BriefLine("CVE-2026-0001 is in 2 of them.", listOf("a", "b")),
                    ),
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

        rule.onNodeWithText("Qilin hit a clinic.", substring = true).performClick()

        assertEquals("b", opened?.activityKey)
    }

    @Test
    fun aSentenceAboutSeveralStoriesListsThemFirst() {
        var opened: Story? = null
        rule.setScreen { BriefHeader(ready(BriefLine("Two clinics were hit.", listOf("a", "b"))), onOpenStory = { opened = it }) }

        rule.onNodeWithText("Two clinics were hit.", substring = true).performClick()
        rule.onNodeWithText("Title a").assertIsDisplayed()
        rule.onNodeWithText("Title b").performClick()

        assertEquals("b", opened?.activityKey)
    }

    @Test
    fun eachSentenceIsItsOwnButtonOfAtLeast48dp() {
        rule.setScreen {
            Surface { BriefHeader(ready(BriefLine("Two new stories.", listOf("a", "b")), BriefLine("Qilin hit a clinic.", listOf("b"))), onOpenStory = {}) }
        }

        listOf("Two new stories.", "Qilin hit a clinic.").forEach { sentence ->
            rule.onNodeWithText(sentence)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assert(SemanticsMatcher("says what a tap does") { it.config[SemanticsActions.OnClick].label == "Show the stories" })
                .assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun readAllAddsNoHeightToTheCompactHeader() {
        fun lines(vararg text: String) = ready(*text.map { BriefLine(it, listOf("a")) }.toTypedArray())
        var brief by mutableStateOf(lines("First.", "Second."))
        rule.setScreen { Surface { BriefHeader(brief, onOpenStory = {}, compact = true) } }
        val without = height()

        brief = lines("First.", "Second.", "Third.")
        rule.waitForIdle()

        rule.onNodeWithText("Read all").assertIsDisplayed()
        assertEquals(without, height())
    }

    @Test
    fun aSearchedListReportsNoBriefAsShown() {
        val shown = mutableListOf<BriefUi>()
        rule.setScreen {
            FeedScreen(
                items = pagingItemsOf(emptyList<FeedRow>()),
                initialQuery = "qilin",
                total = 0,
                offlineSince = null,
                sections = SectionsState.Loading,
                selectedSection = null,
                onQueryChange = {},
                onSectionSelected = {},
                onRetrySections = {},
                onOpenStory = {},
                brief = BriefUi.FirstVisit,
                onBriefShown = { shown += it },
            )
        }
        rule.waitForIdle()

        assertEquals(listOf<BriefUi>(BriefUi.Hidden), shown)
    }

    @Test
    fun aThirdSentenceOpensWhenAskedFor() {
        val lines = listOf("First.", "Second.", "Third.").map { BriefLine(it, listOf("a")) }
        rule.setScreen { Surface { BriefHeader(ready(*lines.toTypedArray()), onOpenStory = {}) } }

        rule.onNodeWithText("Third.").assertDoesNotExist()
        rule.onNodeWithText("Read all").performClick()

        rule.onNodeWithText("Third.").assertIsDisplayed()
    }
}
