package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals

/** The watch above the feed: the dial, what it says, and the slim bar it leaves behind. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedDialTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val day = now.atZone(ZoneOffset.UTC).toLocalDate()

    private fun rows(): List<FeedRow> =
        listOf<FeedRow>(FeedRow.Day(day)) +
            List(20) { FeedRow.Story(card("k$it").copy(publishedAt = now.minusSeconds(3_600L * (it + 1))), day) }

    @Composable
    private fun Feed(
        section: String? = null,
        loadedAt: Instant? = null,
        nextAlertAt: Instant? = now.plusSeconds(6 * 3_600),
    ) = FeedScreen(
        items = pagingItemsOf(rows()),
        initialQuery = "",
        total = 80,
        offlineSince = null,
        sections = SectionsState.Loading,
        selectedSection = section,
        onQueryChange = {},
        onSectionSelected = {},
        onRetrySections = {},
        onOpenStory = {},
        filters = FeedFilters(),
        now = { now },
        live = LiveState(lastSuccessAt = now.minusSeconds(12)),
        nextAlertAt = nextAlertAt,
        loadedAt = loadedAt,
    )

    private fun dial() = rule.onNodeWithTag("watch-dial")

    private fun there(matcher: SemanticsMatcher) = rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun description() = dial().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    private fun scrollUp() {
        repeat(2) { rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
        rule.waitForIdle()
    }

    @Test
    fun `the dial collapses on scroll and leaves the slim bar`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        dial().assertIsDisplayed()

        scrollUp()

        dial().assertIsNotDisplayed()
        rule.onNodeWithText("Threat feed").assertIsDisplayed()
        rule.onNodeWithText("LIVE").assertIsDisplayed()
    }

    @Test
    fun `the dial reads as one plain sentence with no seconds in it`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        assertEquals("Watch dial: 20 listed stories from the last 24 hours. Next alert at 6:00 PM.", description().replace('\u202f', ' '))
    }

    @Test
    fun `with no alert to come the dial and the line under it say nothing about one`() {
        rule.setScreen { Feed(nextAlertAt = null) }
        rule.waitForIdle()
        assertEquals("Watch dial: 20 listed stories from the last 24 hours.", description())
        assertEquals(0, there(hasTestTag("next-alert")))
    }

    @Test
    fun `the next alert is counted down under the dial`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        rule.onNodeWithTag("next-alert").assertIsDisplayed()
        assertEquals(1, there(hasContentDescription("Next alert at 6:00", substring = true).and(hasTestTag("next-alert"))))
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun `a short window has the slim bar only`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        rule.onNodeWithText("Threat feed").assertIsDisplayed()
        assertEquals(0, there(hasTestTag("watch-dial")))
    }

    @Test
    fun `only the newest story of the unfiltered feed leads`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        assertEquals(1, there(hasText("Glance k0")))
        assertEquals(0, there(hasText("Glance k1")))
        rule.onNodeWithText("Title k1").assertIsDisplayed()
    }

    @Test
    fun `a narrowed list has no lead and says when it was loaded`() {
        rule.setScreen { Feed(section = "ransomware_activity", loadedAt = now.minusSeconds(300)) }
        rule.waitForIdle()
        assertEquals(0, there(hasText("Glance k0")))
        assertEquals(0, there(hasText("LIVE")))
        assertEquals(1, there(hasText("LOADED 11:55", substring = true)))
    }

    @Test
    fun `a filtered list says when it was loaded`() {
        rule.setScreen {
            FilteredFeedScreen(
                items = pagingItemsOf(rows()),
                filters = FeedFilters(ransomware = true),
                total = 3,
                sections = SectionsState.Loading,
                onFiltersChange = {},
                onRetrySections = {},
                onBack = {},
                onOpenStory = {},
                onWatch = {},
                now = { now },
                loadedAt = now.minusSeconds(300),
            )
        }
        rule.waitForIdle()
        assertEquals(1, there(hasText("LOADED 11:55", substring = true)))
    }
}
