package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.assertSketchBudget
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class StoryDetailScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun show(
        state: StoryDetailState,
        protected: Boolean = false,
        onRetry: () -> Unit = {},
        folded: Set<String> = emptySet(),
        onOpenSource: (String) -> Unit = {},
    ) = rule.setScreen { Screen(state, protected, onRetry, folded, onOpenSource) }

    @Composable
    private fun Screen(
        state: StoryDetailState,
        protected: Boolean = false,
        onRetry: () -> Unit = {},
        folded: Set<String> = emptySet(),
        onOpenSource: (String) -> Unit = {},
    ) {
        var collapsed by remember { mutableStateOf(folded) }
        StoryDetailScreen(
            key = "k1",
            hintTitle = "Qilin affiliates pivot to ESXi",
            hintSection = "Ransomware",
            state = state,
            collapsed = collapsed,
            onCollapsedChange = { collapsed = it },
            onBack = {},
            onRetry = onRetry,
            onOpenSource = onOpenSource,
            screenProtected = protected,
        )
    }

    private val longStory =
        story().copy(
            summary = "Affiliates moved from Windows encryptors to hypervisors. ".repeat(30),
            howTheAttackWorks = "A phished VPN account, then lateral movement to vCenter. ".repeat(30),
        )

    private fun header(title: String) = rule.onNode(hasText(title) and isHeading())

    private fun chip(title: String) = rule.onNode(hasText(title) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun scrollTo(matcher: SemanticsMatcher) = rule.onNodeWithTag(STORY_LIST_TAG).performScrollToNode(matcher)

    private fun menu(item: String) {
        rule.onNodeWithContentDescription("Expand or collapse sections").performClick()
        rule.onNodeWithText(item).performClick()
        rule.waitForIdle()
    }

    /** The jump waits for a folded section to stop growing, which takes frames on the test clock. */
    private fun settle() {
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    @Test
    fun aLoadedStoryShowsTheIndicatorStripUnderTheTitleAndTheBodyBelow() {
        val host = show(StoryDetailState.Loaded(story()))
        rule.waitForIdle()
        header("Indicators").assertIsDisplayed()
        chip("Indicators").assertIsSelected()
        rule.onNodeWithText("CVE-2026-0001").assertIsDisplayed()
        rule.onNodeWithText("T1486").assertIsDisplayed()
        rule.assertSketchBudget()
        rule.captureVariants(host, "story_loaded")
    }

    @Test
    fun aRestrictedStoryShowsTheScreenCaptureBlockedChipWithTheShushMini() {
        val host = show(StoryDetailState.Loaded(story().copy(tlp = Tlp.Red)), protected = true)
        rule.waitForIdle()
        rule.onNodeWithText("Screen capture blocked").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:mini"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "story_restricted")
    }

    @Test
    fun anUnrestrictedStoryHasNoChipAndNoMini() {
        show(StoryDetailState.Loaded(story().copy(tlp = Tlp.Green)), protected = false)
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:mini"))
        assertEquals(0, rule.onAllNodesWithTextCount("Screen capture blocked"))
    }

    @Test
    fun theLoadingStateShowsTheHintTitleFromTheCard() {
        show(StoryDetailState.Loading)
        rule.waitForIdle()
        rule.onNodeWithText("Qilin affiliates pivot to ESXi").assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun aFailedLoadShowsTheWireFixerAndRetryCallsBack() {
        var retried = 0
        val host = show(StoryDetailState.Failed(DataError.Network.Timeout), onRetry = { retried++ })
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        // Capture before the tap: the old baseline caught the press ripple mid-animation.
        rule.captureVariants(host, "story_failed")
        rule.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun theLoadingAndFailedStatesHaveNoIndexBar() {
        show(StoryDetailState.Loading)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Expand or collapse sections").assertDoesNotExist()
    }

    @Test
    fun aSectionWithNothingInItIsInNeitherTheBodyNorTheIndex() {
        val bare =
            story().copy(
                actorNames = emptyList(),
                techniques = emptyList(),
                cves = emptyList(),
                howTheAttackWorks = "  ",
                analystObservation = null,
                source = "",
                sourceUrl = null,
            )
        show(StoryDetailState.Loaded(bare))
        rule.waitForIdle()
        chip("At a glance").assertExists()
        chip("Summary").assertExists()
        listOf("Indicators", "How the attack works", "Analyst observation", "Entities", "Source").forEach {
            rule.onAllNodes(hasText(it)).assertCountEquals(0)
        }
    }

    @Test
    fun aHeadingFoldsItsSectionAndUnfoldsItAgain() {
        show(StoryDetailState.Loaded(story()))
        scrollTo(hasText("Summary") and isHeading())
        header("Summary").assert(hasStateDescription("Expanded")).performClick()
        rule.waitForIdle()
        header("Summary").assert(hasStateDescription("Collapsed"))
        // Only the heading and the index chip still say "Summary": the body, which says it too, has gone.
        rule.onAllNodes(hasText("Summary")).assertCountEquals(2)
        header("Summary").performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasText("Summary")).assertCountEquals(3)
    }

    @Test
    fun theMenuFoldsAndUnfoldsEverySection() {
        show(StoryDetailState.Loaded(story()))
        rule.waitForIdle()
        menu("Collapse all")
        // Folded, the seven headings fit on one screen with their summaries standing in.
        listOf("Indicators", "At a glance", "Summary", "How the attack works", "Analyst observation", "Entities", "Source").forEach {
            scrollTo(hasText(it) and isHeading())
            header(it).assert(hasStateDescription("Collapsed"))
        }
        header("Indicators").assert(hasText("Qilin, CVE-2026-0001, T1486"))
        header("Entities").assert(hasText("Actors, Techniques, CVEs"))
        rule.onNodeWithText("Observation").assertDoesNotExist()
        rule.onNodeWithText("Open source").assertDoesNotExist()

        menu("Expand all")
        listOf("Indicators", "At a glance", "Summary", "How the attack works", "Analyst observation", "Entities", "Source").forEach {
            scrollTo(hasText(it) and isHeading())
            header(it).assert(hasStateDescription("Expanded"))
        }
    }

    @Test
    fun anIndexChipJumpsToItsSectionAndMarksIt() {
        show(StoryDetailState.Loaded(longStory))
        rule.waitForIdle()
        rule.onNodeWithText("Observation").assertDoesNotExist()
        chip("Analyst observation").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("Observation").assertIsDisplayed()
        chip("Analyst observation").assertIsSelected()
    }

    @Test
    fun aJumpUnfoldsAFoldedSectionAndBringsItToTheTop() {
        show(StoryDetailState.Loaded(longStory), folded = StorySection.entries.map { it.name }.toSet())
        rule.waitForIdle()
        chip("Summary").performClick()
        settle()
        header("Summary").assert(hasStateDescription("Expanded"))
        // Just below the back button, which is 48dp tall.
        header("Summary").assertTopPositionInRootIsEqualTo(48.dp)
        chip("Summary").assertIsSelected()
    }

    @Test
    fun theSameJumpLandsWithMotionOn() {
        rule.setContent {
            TestTheme(reduced = false) { Screen(StoryDetailState.Loaded(longStory), folded = StorySection.entries.map { it.name }.toSet()) }
        }
        rule.waitForIdle()
        chip("Summary").performClick()
        settle()
        header("Summary").assertTopPositionInRootIsEqualTo(48.dp)
    }

    @Test
    fun theIndexFollowsTheScrollPosition() {
        show(StoryDetailState.Loaded(longStory))
        rule.waitForIdle()
        chip("Indicators").assertIsSelected()
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey(StorySection.HowItWorks.name)
        rule.waitForIdle()
        chip("How the attack works").assertIsSelected()
        chip("Indicators").assertIsNotSelected()
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey("header")
        rule.waitForIdle()
        chip("Indicators").assertIsSelected()
    }

    @Test
    fun theSourceButtonStillHandsOverTheStoryLink() {
        var opened: String? = null
        show(StoryDetailState.Loaded(story()), onOpenSource = { opened = it })
        scrollTo(hasText("Open source"))
        rule.onNodeWithText("Open source").performClick()
        assertEquals("https://example.org/k1", opened)
    }

    @Test
    fun foldedSectionsKeepTheirHeadingsAndSummaries() {
        val host = show(StoryDetailState.Loaded(story()), folded = StorySection.entries.map { it.name }.toSet())
        rule.waitForIdle()
        rule.captureVariants(host, "story_folded")
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
