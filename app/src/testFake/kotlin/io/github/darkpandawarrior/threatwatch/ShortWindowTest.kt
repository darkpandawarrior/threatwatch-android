package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A phone on its side. The sections move to a rail so that the stories keep the height. The window here is 832 by
 * 360, a phone's 384 less its status bar, which the test device does not draw.
 */
@Config(sdk = [35], qualifiers = "w832dp-h360dp-land-mdpi")
class ShortWindowTest : RealAppTest("Feed") {
    /** The section chips take their height too, so both must be in before the room is judged. */
    @Before
    fun listIsIn() {
        await(hasText("All") and isSelectable())
        await(hasTestTag("feed-story"))
        rule.waitForIdle()
    }

    @Test
    fun `sideways the sections are on a rail and a whole story shows`() {
        assertOnRail()
        assertWholeStory()
    }

    @Test
    @Config(fontScale = 1.3f)
    fun `sideways with large text a whole story still shows`() {
        assertOnRail()
        assertWholeStory()
    }

    @Test
    fun `the rail moves between the sections`() {
        val radar = hasText("Map") and isSelectable() and hasAnyAncestor(hasTestTag("nav-rail"))
        rule.onNode(radar).performClick()
        rule.waitForIdle()
        rule.onNode(radar).assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-port-mdpi")
    fun `upright the sections stay at the bottom`() {
        assertEquals(1, count(hasTestTag("nav-bar")))
        assertEquals(0, count(hasTestTag("nav-rail")))
    }

    private fun assertOnRail() {
        assertEquals(1, count(hasTestTag("nav-rail")))
        assertEquals(0, count(hasTestTag("nav-bar")))
    }

    private fun assertWholeStory() {
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        // A row the list has composed ahead has no size, and would pass for a whole one.
        val stories = rule.onAllNodes(hasTestTag("feed-story")).fetchSemanticsNodes().filter { it.size.height > 0 }
        assertTrue(
            stories.any { it.boundsInRoot.height >= it.size.height && it.boundsInRoot.bottom <= screen.bottom },
            "no whole story in $screen: ${stories.map { "${it.boundsInRoot} of height ${it.size.height}" }}",
        )
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size
}
