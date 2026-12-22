package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    ) = rule.setScreen {
        StoryDetailScreen(
            key = "k1",
            hintTitle = "Qilin affiliates pivot to ESXi",
            hintSection = "Ransomware",
            state = state,
            onBack = {},
            onRetry = onRetry,
            onOpenSource = {},
            screenProtected = protected,
        )
    }

    @Test
    fun aLoadedStoryShowsTheIndicatorStripUnderTheTitleAndTheBodyBelow() {
        val host = show(StoryDetailState.Loaded(story()))
        rule.waitForIdle()
        rule.onNodeWithText("Indicators", ignoreCase = true).assertIsDisplayed()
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

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
