package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.OfflineNoticeBanner
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.PartialErrorBanner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun liveRegion(mode: LiveRegionMode) =
    SemanticsMatcher("liveRegion is $mode") { it.config.getOrNull(SemanticsProperties.LiveRegion) == mode }

/** TalkBack reads these out without being focused: a full error interrupts, the banners over content wait their turn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class BannerLiveRegionTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun anErrorIsAnnouncedAssertively() {
        rule.setScreen { ErrorState("The server had a problem.", onRetry = {}) }
        rule.onNodeWithText("The server had a problem.").assert(liveRegion(LiveRegionMode.Assertive))
    }

    @Test
    fun aPartialErrorBannerIsAnnouncedPolitely() {
        rule.setScreen { PartialErrorBanner("Matches did not load.", onRetry = {}) }
        rule.onNode(liveRegion(LiveRegionMode.Polite)).assert(hasAnyDescendant(hasText("Matches did not load.")))
    }

    @Test
    fun anOfflineBannerIsAnnouncedPolitely() {
        rule.setScreen { OfflineNoticeBanner("Showing a saved copy.", onRetry = {}) }
        rule.onNode(liveRegion(LiveRegionMode.Polite)).assert(hasAnyDescendant(hasText("Showing a saved copy.")))
    }
}
